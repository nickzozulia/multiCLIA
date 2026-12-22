package core.commands;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class KeyboardLayouts {

    private static final Map<String, String> OTHER_SCRIPTS = Map.of(
            "йцукенгшщзхъфывапролджэячсмитьбюёіїєґ", "qwertyuiop[]asdfghjkl;'zxcvbnm,.`s]'`");

    private static final Map<String, String> LATIN_LAYOUTS = Map.of(
            "yzüöäß", "zy[;'-",
            "aqzw,mù:;", "qawzm;'.,",
            "ñç", ";\\",
            "ąćęłńóśźż", "acelnoszz");

    private KeyboardLayouts() {}

    static List<String> otherScript(String word) {
        Set<String> variants = new LinkedHashSet<>();
        for (Map.Entry<String, String> layout : OTHER_SCRIPTS.entrySet()) {
            if (word.chars().noneMatch(ch -> ch > 127 && layout.getKey().indexOf(ch) >= 0)) continue;
            variants.add(convert(word, layout.getKey(), layout.getValue()));
        }
        return new ArrayList<>(variants);
    }

    static List<String> otherLatin(String word) {
        Set<String> variants = new LinkedHashSet<>();
        for (Map.Entry<String, String> layout : LATIN_LAYOUTS.entrySet()) {
            String converted = convert(word, layout.getKey(), layout.getValue());
            if (!converted.equals(word)) variants.add(converted);
        }
        return new ArrayList<>(variants);
    }

    private static String convert(String word, String from, String to) {
        StringBuilder result = new StringBuilder();
        for (char ch : word.toCharArray()) {
            int at = from.indexOf(ch);
            result.append(at >= 0 ? to.charAt(at) : ch);
        }
        return result.toString();
    }
}
