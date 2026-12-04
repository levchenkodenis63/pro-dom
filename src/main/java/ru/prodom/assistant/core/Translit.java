package ru.prodom.assistant.core;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Транслитерация имён кириллица ↔ латиница, чтобы «Левченко» и «Levchenko» находили одного человека.
 * Используется в {@link SalesQueries} (поиск) и в модуле ai (обезличивание имён).
 */
public final class Translit {

    private Translit() { }

    private static final Map<Character, String> RU_TO_LAT = new HashMap<>();
    static {
        RU_TO_LAT.put('а', "a"); RU_TO_LAT.put('б', "b"); RU_TO_LAT.put('в', "v"); RU_TO_LAT.put('г', "g");
        RU_TO_LAT.put('д', "d"); RU_TO_LAT.put('е', "e"); RU_TO_LAT.put('ё', "e"); RU_TO_LAT.put('ж', "zh");
        RU_TO_LAT.put('з', "z"); RU_TO_LAT.put('и', "i"); RU_TO_LAT.put('й', "i"); RU_TO_LAT.put('к', "k");
        RU_TO_LAT.put('л', "l"); RU_TO_LAT.put('м', "m"); RU_TO_LAT.put('н', "n"); RU_TO_LAT.put('о', "o");
        RU_TO_LAT.put('п', "p"); RU_TO_LAT.put('р', "r"); RU_TO_LAT.put('с', "s"); RU_TO_LAT.put('т', "t");
        RU_TO_LAT.put('у', "u"); RU_TO_LAT.put('ф', "f"); RU_TO_LAT.put('х', "h"); RU_TO_LAT.put('ц', "ts");
        RU_TO_LAT.put('ч', "ch"); RU_TO_LAT.put('ш', "sh"); RU_TO_LAT.put('щ', "sch"); RU_TO_LAT.put('ъ', "");
        RU_TO_LAT.put('ы', "y"); RU_TO_LAT.put('ь', ""); RU_TO_LAT.put('э', "e"); RU_TO_LAT.put('ю', "yu");
        RU_TO_LAT.put('я', "ya");
    }

    /** Диграфы латиницы → кириллица, от длинных к коротким. */
    private static final String[][] LAT_DIGRAPHS = {
            {"shch", "щ"}, {"sch", "щ"}, {"zh", "ж"}, {"kh", "х"}, {"ch", "ч"}, {"sh", "ш"},
            {"yu", "ю"}, {"ya", "я"}, {"yo", "ё"}, {"ts", "ц"}, {"ye", "е"}, {"ie", "е"}
    };

    private static final Map<Character, String> LAT_TO_RU = new HashMap<>();
    static {
        LAT_TO_RU.put('a', "а"); LAT_TO_RU.put('b', "б"); LAT_TO_RU.put('c', "ц"); LAT_TO_RU.put('d', "д");
        LAT_TO_RU.put('e', "е"); LAT_TO_RU.put('f', "ф"); LAT_TO_RU.put('g', "г"); LAT_TO_RU.put('h', "х");
        LAT_TO_RU.put('i', "и"); LAT_TO_RU.put('j', "й"); LAT_TO_RU.put('k', "к"); LAT_TO_RU.put('l', "л");
        LAT_TO_RU.put('m', "м"); LAT_TO_RU.put('n', "н"); LAT_TO_RU.put('o', "о"); LAT_TO_RU.put('p', "п");
        LAT_TO_RU.put('q', "к"); LAT_TO_RU.put('r', "р"); LAT_TO_RU.put('s', "с"); LAT_TO_RU.put('t', "т");
        LAT_TO_RU.put('u', "у"); LAT_TO_RU.put('v', "в"); LAT_TO_RU.put('w', "в"); LAT_TO_RU.put('x', "кс");
        LAT_TO_RU.put('y', "ы"); LAT_TO_RU.put('z', "з");
    }

    /** Кириллица → латиница. Латиница и прочие символы проходят как есть (в lower case). */
    public static String toLatin(String s) {
        if (s == null) return null;
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toLowerCase(Locale.ROOT).toCharArray()) {
            sb.append(RU_TO_LAT.getOrDefault(c, String.valueOf(c)));
        }
        return sb.toString();
    }

    /** Латиница → кириллица (best-effort). Кириллица проходит как есть (в lower case). */
    public static String toCyrillic(String s) {
        if (s == null) return null;
        String low = s.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder(low.length());
        int i = 0;
        while (i < low.length()) {
            boolean matched = false;
            for (String[] d : LAT_DIGRAPHS) {
                if (low.startsWith(d[0], i)) {
                    sb.append(d[1]);
                    i += d[0].length();
                    matched = true;
                    break;
                }
            }
            if (!matched) {
                char c = low.charAt(i);
                sb.append(LAT_TO_RU.getOrDefault(c, String.valueOf(c)));
                i++;
            }
        }
        return sb.toString();
    }

    /** Исходная строка + её латинизированная и кириллизованная формы (для поиска в любом написании). */
    public static Stream<String> variants(String s) {
        return Stream.of(s, toLatin(s), toCyrillic(s)).filter(v -> v != null && !v.isBlank()).distinct();
    }
}
