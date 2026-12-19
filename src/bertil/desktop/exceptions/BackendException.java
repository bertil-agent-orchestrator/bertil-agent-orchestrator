package bertil.desktop.exceptions;

import java.util.HashMap;
import java.util.Map;

public class BackendException extends Exception {

    private final Map<String, String> metadata;

    // Wraps another exception, keeping only its message.
    public BackendException(Throwable throwable) {
        this(throwable.getMessage());
    }

    // Wraps another exception, keeping its message and adding metadata that is logged with it.
    public BackendException(Throwable throwable, Map<String, String> metadata) {
        this(throwable.getMessage(), metadata);
    }

    // An exception with a message and no metadata.
    public BackendException(String message) {
        this(message, new HashMap<>());
    }

    // The metadata is copied, so it can still be added to later even if the given map is immutable.
    public BackendException(String message, Map<String, String> metadata) {
        super(message);
        this.metadata = new HashMap<>(metadata);
    }

    // Adds a key and value that LogService writes out together with the exception.
    public void addMetadata(String key, String value) {
        this.metadata.put(key, value);
    }

    // The metadata added so far.
    public Map<String, String> getMetadata() {
        return this.metadata;
    }

}
