package ru.prodom.assistant.core;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.prodom.assistant.core.SalesViews.*;
import ru.prodom.assistant.core.internal.ClientRepository;
import ru.prodom.assistant.core.internal.DealRepository;
import ru.prodom.assistant.core.internal.EmployeeRepository;
import ru.prodom.assistant.core.internal.InteractionRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Запросы на чтение для ИИ и интерфейсов. Возвращает только модели из {@link SalesViews}. */
@Service
@Transactional(readOnly = true)
public class SalesQueries {

    private static final List<DealStage> OPEN = Arrays.stream(DealStage.values()).filter(DealStage::isOpen).toList();

    private final ClientRepository clients;
    private final DealRepository deals;
    private final EmployeeRepository employees;
    private final InteractionRepository interactions;
    private final Clock clock;

    public SalesQueries(ClientRepository clients, DealRepository deals, EmployeeRepository employees,
                        InteractionRepository interactions, Optional<Clock> clock) {
        this.clients = clients;
        this.deals = deals;
        this.employees = employees;
        this.interactions = interactions;
        this.clock = clock.orElse(Clock.systemUTC());
    }

    /**
     * Поиск клиента по имени из вопроса в любом падеже: «Громовым» → «Громов».
     * Простая эвристика по основе слова; TODO: при необходимости заменить на триграммы PostgreSQL (pg_trgm).
     */
    public List<ClientSummary> findClients(String query) {
        return bestMatches(query, clients::findByNameIgnoreCase, clients::findTop10ByNameContainingIgnoreCase)
                .stream().map(this::summary).toList();
    }

    public List<ClientSummary> openClients() {
        Instant now = clock.instant();
        return deals.findByStageIn(OPEN).stream()
                .sorted(Comparator.comparingLong((Deal d) -> d.idleDays(now)).reversed())
                .map(d -> summary(d.getClient()))
                .distinct()
                .toList();
    }

    public Optional<ClientCard> clientCard(UUID clientId) {
        return clients.findById(clientId).map(c -> {
            List<TimelineEntry> timeline = new ArrayList<>(interactions.findTop100ByClientIdOrderByOccurredAtDesc(clientId)
                    .stream()
                    .map(i -> new TimelineEntry(i.getOccurredAt(), i.getChannel(), i.getDirection(),
                            i.getEmployee() == null ? null : i.getEmployee().getName(), i.getContent(), i.getDurationSec()))
                    .toList());
            Collections.reverse(timeline);
            return new ClientCard(summary(c), c.getPhone(), dealView(c), timeline);
        });
    }

    /** Открытые сделки, которые стоят дольше нормы своего этапа (или дольше minDays, если он больше). */
    public List<StalledDeal> stalledDeals(int minDays) {
        Instant now = clock.instant();
        return deals.findByStageIn(OPEN).stream()
                .filter(d -> d.idleDays(now) > Math.max(minDays, d.getStage().normDays()))
                .sorted(Comparator.comparingLong((Deal d) -> d.idleDays(now)).reversed())
                .map(d -> new StalledDeal(d.getId(), d.getClient().getId(), d.getClient().getName(),
                        d.getManager() == null ? null : d.getManager().getName(),
                        d.getStage().title(), d.idleDays(now), d.getStage().normDays()))
                .toList();
    }

    public List<ManagerStats> managers(String nameQuery) {
        List<Employee> found = nameQuery == null || nameQuery.isBlank()
                ? employees.findByActiveTrue()
                : bestMatches(nameQuery, employees::findByNameIgnoreCase, employees::findByNameContainingIgnoreCase);
        return found.stream().map(this::stats).toList();
    }

    public SalesSummary summary() {
        Instant now = clock.instant();
        List<Deal> open = deals.findByStageIn(OPEN);
        Map<String, Long> byStage = open.stream()
                .collect(Collectors.groupingBy(d -> d.getStage().title(), LinkedHashMap::new, Collectors.counting()));
        int stalled = (int) open.stream().filter(d -> d.idleDays(now) > d.getStage().normDays()).count();
        List<ManagerStats> managers = employees.findByActiveTrue().stream().map(this::stats).toList();
        return new SalesSummary(open.size(), stalled, byStage, managers);
    }

    public List<PersonName> knownPeople() {
        return Stream.concat(
                clients.findAll().stream().map(c -> new PersonName(c.getId(), c.getName(), PersonKind.CLIENT)),
                employees.findAll().stream().map(e -> new PersonName(e.getId(), e.getName(), PersonKind.EMPLOYEE))
        ).toList();
    }

    // ---------------------------------------------------------------------------------------------

    private ClientSummary summary(Client c) {
        Optional<Deal> deal = deals.findFirstByClientIdOrderByStageChangedAtDesc(c.getId());
        return new ClientSummary(c.getId(), c.getName(), c.getPhone(), c.getAbout(),
                c.getManager() == null ? null : c.getManager().getName(),
                deal.map(d -> d.getStage().title()).orElse(null),
                deal.map(d -> d.idleDays(clock.instant())).orElse(0L));
    }

    private DealView dealView(Client c) {
        return deals.findFirstByClientIdOrderByStageChangedAtDesc(c.getId())
                .map(d -> new DealView(d.getId(), d.getTitle(), d.getStage().title(),
                        d.getOpportunity(), d.getCurrency(), d.getBeginDate(), d.getCloseDate(),
                        d.getSourceId(), d.getSourceDescription(), d.getComments()))
                .orElse(null);
    }

    private ManagerStats stats(Employee e) {
        Instant now = clock.instant();
        List<Deal> all = deals.findByManagerId(e.getId());
        List<Deal> open = all.stream().filter(d -> d.getStage().isOpen()).toList();
        int stalled = (int) open.stream().filter(d -> d.idleDays(now) > d.getStage().normDays()).count();
        long reachedContract = all.stream()
                .filter(d -> d.getStage() == DealStage.CONTRACT || d.getStage() == DealStage.WON).count();
        double share = all.isEmpty() ? 0 : (double) reachedContract / all.size();
        return new ManagerStats(e.getId(), e.getName(), open.size(), stalled, null, share);
    }

    /**
     * Сначала точное совпадение имени: модель передаёт в инструмент метку, а {@code Anonymizer} превращает её
     * в полное имя («Иван Громов») — по нему нужен ровно этот человек, а не все Иваны.
     * Иначе ищем по основам слов и оставляем тех, у кого совпало больше всего слов:
     * «Иваном Громовым» → Иван Громов, а не все Иваны и все Громовы.
     */
    private static <T> List<T> bestMatches(String query, Function<String, List<T>> exact,
                                           Function<String, List<T>> byPart) {
        if (query == null || query.isBlank()) return List.of();
        List<T> exactHits = exact.apply(query.trim());
        if (!exactHits.isEmpty()) return exactHits;
        // Полное совпадение в другом написании (кириллица ↔ латиница)
        List<T> translitExact = exact.apply(Translit.toLatin(query.trim()));
        if (!translitExact.isEmpty()) return translitExact;
        Map<T, Long> hits = stems(query)
                .flatMap(Translit::variants)
                .distinct()
                .flatMap(stem -> byPart.apply(stem).stream())
                .collect(Collectors.groupingBy(Function.identity(), LinkedHashMap::new, Collectors.counting()));
        long best = hits.values().stream().mapToLong(Long::longValue).max().orElse(0);
        return hits.entrySet().stream().filter(e -> e.getValue() == best).map(Map.Entry::getKey).toList();
    }

    /** «что у нас с Громовым?» → ["Гром", ...]: основы слов длиной от 4 букв без окончания. */
    private static Stream<String> stems(String query) {
        return Arrays.stream(query.split("[^\\p{L}]+"))
                .filter(w -> w.length() >= 4)
                .map(w -> w.length() > 5 ? w.substring(0, w.length() - 2) : w);
    }
}
