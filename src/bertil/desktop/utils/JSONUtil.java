package bertil.desktop.utils;

import bertil.desktop.exceptions.BackendException;
import com.google.gson.Gson;

public abstract class JSONUtil {

    // Converts an object to JSON; Gson leaves out fields that are null.
    public static String toString(Object object) {
        return new Gson().toJson(object);
    }

    // Parses JSON into an object of the class, throwing a BackendException for invalid JSON.
    public static <T> T parse(String json, Class<T> c) throws BackendException {
        return parse(new Gson(), json, c);
    }

    // Parses with the given Gson, so callers can use differently configured instances; Gson's errors become BackendExceptions.
    private static <T> T parse(Gson gson, String json, Class<T> c) throws BackendException {
        try {
            return gson.fromJson(json, c);
        } catch (Exception e) {
            throw new BackendException(e);
        }
    }

}
