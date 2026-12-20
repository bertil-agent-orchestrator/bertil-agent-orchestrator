package bertil.orchestrator.utils;

// Small string helpers used across the server.
public abstract class StringUtil {

    // Whether the string is null, empty or only whitespace.
    public static boolean isEmpty(String s) {
        return s == null || s.isBlank();
    }

    // The string, or defaultValue when it is null.
    public static String coalesce(String s, String defaultValue) {
        return s == null ? defaultValue : s;
    }

    // Escapes line breaks, tabs and other control characters, so the text stays on one line in a log: CR, LF and tab become \r, \n and \t, and any other becomes a backslash followed by u and four hex digits.
    public static String escapeControlCharacters(String s) {
        StringBuilder escaped = new StringBuilder();
        for (char character : s.toCharArray()) {
            // The usual escapes for the three that are common in text, so they stay readable
            if (character == '\n') {
                escaped.append("\\n");
            } else if (character == '\r') {
                escaped.append("\\r");
            } else if (character == '\t') {
                escaped.append("\\t");
            } else if (Character.isISOControl(character) || Character.getType(character) == Character.LINE_SEPARATOR || Character.getType(character) == Character.PARAGRAPH_SEPARATOR) {
                // Any other control character or Unicode line separator is written as its code, so it can't break the line
                escaped.append(String.format("\\u%04x", (int) character));
            } else {
                escaped.append(character);
            }
        }
        return escaped.toString();
    }

}
