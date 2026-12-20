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

}
