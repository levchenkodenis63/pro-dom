package ru.prodom.assistant.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;
import ru.prodom.assistant.ai.internal.ClientVerdict;
import ru.prodom.assistant.ai.internal.ClientVerdictRepository;
import ru.prodom.assistant.core.CoreEvents;
import ru.prodom.assistant.core.SalesQueries;
import ru.prodom.assistant.core.SalesViews.ClientCard;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Пересчитывает вердикт по клиенту при каждом новом взаимодействии, смене этапа или зависании сделки.
 * Слушатели асинхронные и транзакционные; Spring Modulith повторит событие, если обработка упала.
 *
 * <p>TODO: при активной переписке схлопывать события (пересчитывать не чаще раза в N минут на клиента).
 */
@Service
class VerdictService {

    private static final Logger log = LoggerFactory.getLogger(VerdictService.class);
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /** Структурированный ответ модели. */
    record VerdictDraft(ClientStatus status, String verdict, String recommendation) { }

    private final SalesQueries queries;
    private final ClientVerdictRepository verdicts;
    private final ModelRouter models;
    private final Anonymizer anonymizer;
    private final ApplicationEventPublisher events;
    private final String systemPrompt;
    private final ZoneId zone;

    VerdictService(SalesQueries queries, ClientVerdictRepository verdicts, ModelRouter models, Anonymizer anonymizer,
                   ApplicationEventPublisher events,
                   @Value("classpath:prompts/verdict-system.st") Resource prompt,
                   @Value("${prodom.timezone:Europe/Samara}") String timezone) {
        this.queries = queries;
        this.verdicts = verdicts;
        this.models = models;
        this.anonymizer = anonymizer;
        this.events = events;
        this.systemPrompt = DirectorAssistant.read(prompt);
        this.zone = ZoneId.of(timezone);
    }

    @ApplicationModuleListener
    void on(CoreEvents.InteractionRecorded event) {
        recompute(event.clientId());
    }

    @ApplicationModuleListener
    void on(CoreEvents.DealStageChanged event) {
        recompute(event.clientId());
    }

    @ApplicationModuleListener
    void on(CoreEvents.DealStalled event) {
        recompute(event.clientId());
    }

    void recompute(UUID clientId) {
        ClientCard card = queries.clientCard(clientId).orElse(null);
        if (card == null) return;
        ClientStatus previous = verdicts.findById(clientId).map(ClientVerdict::getStatus).orElse(null);
        VerdictDraft draft = anonymizer.run(() -> {
            VerdictDraft d = models.call(Purpose.VERDICT, client -> client.prompt()
                    .system(s -> s.text(systemPrompt)
                            .param("today", LocalDate.now(zone).toString())
                            .param("time", LocalTime.now(zone).format(DateTimeFormatter.ofPattern("HH:mm"))))
                    .user(anonymizer.hide(describe(card)))
                    .call()
                    .entity(VerdictDraft.class));
            return new VerdictDraft(d.status(), anonymizer.restore(d.verdict()), anonymizer.restore(d.recommendation()));
        });
        verdicts.upsert(clientId, draft.status().name(), draft.verdict(), draft.recommendation(), Instant.now());
        // Проактивный алерт: вердикт перешёл в «риск потери» — уведомим руководителя сразу, не дожидаясь вопроса.
        if (draft.status() == ClientStatus.AT_RISK && previous != ClientStatus.AT_RISK) {
            events.publishEvent(new VerdictEvents.RiskDetected(clientId, card.client().name(),
                    draft.verdict(), draft.recommendation()));
        }
        log.debug("Вердикт по клиенту {}: {}", clientId, draft.status());
    }

    private String describe(ClientCard card) {
        var c = card.client();
        String header = "Клиент: %s. Запрос: %s. Менеджер: %s. Этап: %s, без движения %d дн."
                .formatted(c.name(), c.about(), c.managerName(), c.stage(), c.idleDays());
        String timeline = card.timeline().stream()
                .map(t -> "- %s · %s · %s%s: %s".formatted(TS.format(t.at().atZone(zone)), t.channel(),
                        t.direction() == ru.prodom.assistant.core.Direction.INBOUND ? "клиент" : "менеджер",
                        t.durationSec() == null ? "" : " (" + t.durationSec() / 60 + " мин)",
                        t.content()))
                .collect(Collectors.joining("\n"));
        return header + "\n\nХронология:\n" + timeline;
    }
}
