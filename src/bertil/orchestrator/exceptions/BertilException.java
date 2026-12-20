package bertil.orchestrator.exceptions;

import java.util.HashMap;
import java.util.Map;

// The server's own error type for everything expected to go wrong, such as an unreadable file; WebServerService logs it with its metadata and answers a general 500, unless it is a BertilBadRequestException.
// A copy of the Claude wrapper's BertilException, so the rest of the server doesn't depend on the wrapper's; TeamMember turns the wrapper's into this one.
public class BertilException extends Exception {

    private final Map<String, String> metadata;

    // Wraps another exception, keeping only its message.
    public BertilException(Throwable throwable) {
        this(throwable.getMessage());
    }

    // An exception with a message and no metadata yet.
    public BertilException(String message) {
        super(message);
        this.metadata = new HashMap<>();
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
