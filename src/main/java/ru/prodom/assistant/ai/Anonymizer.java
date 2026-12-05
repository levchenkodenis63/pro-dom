package ru.prodom.assistant.ai;

import org.springframework.stereotype.Component;
import ru.prodom.assistant.core.SalesQueries;
import ru.prodom.assistant.core.SalesViews.PersonKind;
import ru.prodom.assistant.core.SalesViews.PersonName;
import ru.prodom.assistant.core.Translit;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Обезличивание перед отправкой в модель: имена людей, телефоны и e-mail заменяются метками
 * («Клиент_3», «Сотрудник_1», «Телефон_2»), а в ответе метки подставляются обратно.
 *
 * <p>Метки живут в пределах одного запроса к ассистенту: всё, что модель видит (вопрос, результаты инструментов),
 * обезличивается одним и тем же словарём. Обратная подстановка даёт имя в именительном падеже — это нормально.
 *
 * <p>TODO: учесть адреса участков и другие персональные данные, если они встречаются в переписке.
 */
@Component
public class Anonymizer {

    private static final Pattern PHONE = Pattern.compile("(?:\\+7|8)[\\s\\-()]*\\d{3}[\\s\\-()]*\\d{3}[\\s\\-]*\\d{2}[\\s\\-]*\\d{2}");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.]+");
    // \p{L}{0,4} — допускаем склонение метки моделью («Клиента_1», «Клиенту_1»), чтобы обратная подстановка срабатывала.
    private static final Pattern TOKEN = Pattern.compile("(Клиент|Сотрудник|Телефон|Почта)\\p{L}{0,4}_(\\d+)");
    private static final Duration PEOPLE_TTL = Duration.ofMinutes(10);

    private final SalesQueries queries;
    private final ThreadLocal<Context> current = new ThreadLocal<>();
    private volatile List<PersonPattern> people = List.of();
    private volatile Set<String> ambiguousSurnames = Set.of();
    private volatile Instant peopleLoadedAt = Instant.EPOCH;

    public Anonymizer(SalesQueries queries) {
        this.queries = queries;
    }

    /** Выполнить действие в рамках одного словаря меток. */
    public <T> T run(Supplier<T> action) {
        boolean outer = current.get() == null;
        if (outer) current.set(new Context());
        try {
            return action.get();
        } finally {
            if (outer) current.remove();
        }
    }

    public String hide(String text) {
        if (text == null || text.isEmpty()) return text;
        Context ctx = context();
        String result = text;
        // 1) Полные имена — иначе общая фамилия однофамильца «перехватит» чужое имя («Anna Levchenko» → Anna, а не Denis).
        for (PersonPattern p : people()) {
            result = hide(result, p.fullPattern(), p, ctx);
        }
        // 2) Фамилии отдельно — для падежей и частичных форм. Общие фамилии (у 2+ людей) не трогаем:
        //    «Левченко» оставляем как есть, чтобы модель нашла всех через findClients и уточнила, о ком речь.
        for (PersonPattern p : people()) {
            if (p.surname() == null || !ambiguousSurnames.contains(p.surname())) {
                result = hide(result, p.surnamePattern(), p, ctx);
            }
        }
        result = replace(result, PHONE, "Телефон", ctx);
        result = replace(result, EMAIL, "Почта", ctx);
        return result;
    }

    public String restore(String text) {
        if (text == null) return null;
        Context ctx = context();
        return TOKEN.matcher(text).replaceAll(m -> {
            String base = m.group(1) + "_" + m.group(2); // «Клиента_1» → «Клиент_1»
            return Matcher.quoteReplacement(ctx.real(base));
        });
    }

    /** Модель передаёт в инструмент метку или имя — вернуть реальное значение. */
    public String resolve(String tokenOrValue) {
        return tokenOrValue == null ? null : context().real(tokenOrValue.trim());
    }

    // ---------------------------------------------------------------------------------------------

    private Context context() {
        Context ctx = current.get();
        if (ctx == null) throw new IllegalStateException("Обезличивание вызвано вне Anonymizer.run()");
        return ctx;
    }

    private static String hide(String text, Pattern pattern, PersonPattern p, Context ctx) {
        Matcher m = pattern.matcher(text);
        if (m.find()) {
            String token = ctx.tokenFor(p.fullName(), p.kind() == PersonKind.CLIENT ? "Клиент" : "Сотрудник");
            return m.replaceAll(token);
        }
        return text;
    }

    private static String replace(String text, Pattern pattern, String prefix, Context ctx) {
        return pattern.matcher(text).replaceAll(m -> Matcher.quoteReplacement(ctx.tokenFor(m.group(), prefix)));
    }

    private List<PersonPattern> people() {
        if (Instant.now().isAfter(peopleLoadedAt.plus(PEOPLE_TTL))) {
            people = queries.knownPeople().stream()
                    .filter(p -> p.name() != null && !p.name().isBlank())
                    .map(PersonPattern::of)
                    .sorted(Comparator.comparingInt((PersonPattern p) -> p.fullName().length()).reversed())
                    .toList();
            ambiguousSurnames = people.stream()
                    .map(PersonPattern::surname)
                    .filter(Objects::nonNull)
                    .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
                    .entrySet().stream()
                    .filter(e -> e.getValue() > 1)
                    .map(Map.Entry::getKey)
                    .collect(Collectors.toSet());
            peopleLoadedAt = Instant.now();
        }
        return people;
    }

    /**
     * Два отдельных паттерна: полное имя (в любом написании) и фамилия (для падежей).
     * Имена отдельно не ищем: у разных людей они часто совпадают.
     */
    private record PersonPattern(String fullName, PersonKind kind, String surname,
                                 Pattern fullPattern, Pattern surnamePattern) {
        static PersonPattern of(PersonName p) {
            List<String> full = new ArrayList<>();
            List<String> surname = new ArrayList<>();
            addFullName(full, p.name());
            addSurname(surname, p.name());
            return new PersonPattern(p.name(), p.kind(), canonicalSurname(p.name()), build(full), build(surname));
        }

        private static void addFullName(List<String> out, String name) {
            if (name == null || name.isBlank()) return;
            out.add(Pattern.quote(name));
            out.add(Pattern.quote(Translit.toLatin(name)));
            out.add(Pattern.quote(Translit.toCyrillic(name)));
        }

        private static void addSurname(List<String> out, String name) {
            if (name == null || name.isBlank()) return;
            String[] words = name.trim().split("\\s+");
            String surname = words[words.length - 1];
            if (surname.length() < 4) return;
            for (String v : new String[]{surname, Translit.toLatin(surname), Translit.toCyrillic(surname)}) {
                String stem = v.length() > 5 ? v.substring(0, v.length() - 1) : v;
                out.add(Pattern.quote(stem) + "\\p{L}{0,3}");
            }
        }

        /** Каноническая фамилия (латиница, нижний регистр) — для поиска общих фамилий у разных людей. */
        private static String canonicalSurname(String name) {
            if (name == null || name.isBlank()) return null;
            String[] words = name.trim().split("\\s+");
            String surname = words[words.length - 1];
            return surname.length() < 4 ? null : Translit.toLatin(surname).toLowerCase(Locale.ROOT);
        }

        private static Pattern build(List<String> alternatives) {
            List<String> distinct = alternatives.stream().distinct().toList();
            if (distinct.isEmpty()) return Pattern.compile("(?!)"); // никогда не совпадает
            return Pattern.compile("(?<!\\p{L})(?:" + String.join("|", distinct) + ")(?!\\p{L})",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        }
    }

    private static final class Context {
        private final Map<String, String> realToToken = new HashMap<>();
        private final Map<String, String> tokenToReal = new HashMap<>();
        private final Map<String, Integer> counters = new HashMap<>();

        String tokenFor(String real, String prefix) {
            return realToToken.computeIfAbsent(real, r -> {
                String token = prefix + "_" + counters.merge(prefix, 1, Integer::sum);
                tokenToReal.put(token, r);
                return token;
            });
        }

        String real(String tokenOrValue) {
            return tokenToReal.getOrDefault(tokenOrValue, tokenOrValue);
        }
    }
}
