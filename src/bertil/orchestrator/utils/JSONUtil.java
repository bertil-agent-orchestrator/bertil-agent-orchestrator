package bertil.orchestrator.utils;

import bertil.orchestrator.atomic.AtomicString;
import bertil.orchestrator.exceptions.BertilException;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;

public abstract class JSONUtil {

    // Converts an object to JSON; Gson leaves out fields that are null. An AtomicString, such as a team template's ID, is written as a plain string.
    public static String toString(Object object) {
        // Without the adapter, Gson would write it as an object with its "value" field
        JsonSerializer<AtomicString> atomicStringSerializer = (value, type, context) -> new JsonPrimitive(value.toString());
        return new GsonBuilder().registerTypeHierarchyAdapter(AtomicString.class, atomicStringSerializer).create().toJson(object);
    }

    // Parses JSON into an object of the class, throwing a BertilException for invalid JSON.
    public static <T> T parse(String json, Class<T> c) throws BertilException {
        return parse(new Gson(), json, c);
    }

    // Parses with the given Gson, so callers can use differently configured instances; Gson's errors become BertilExceptions.
    private static <T> T parse(Gson gson, String json, Class<T> c) throws BertilException {
        try {
            return gson.fromJson(json, c);
        } catch (Exception e) {
            throw new BertilException(e);
        }
    }

}
