package bertil.agentinstance;

import java.util.LinkedHashMap;
import java.util.Map;

// Thrown when an agent could not be run at all, such as when its program is missing or the instance has been killed.
// Its own exception, so this package depends on neither Bertil Agent Orchestrator nor any agent's wrapper; its metadata (such as the output of a failed run) is for the caller to log.
public class AgentException extends Exception {

    private final Map<String, String> metadata;

    // Takes what went wrong and what caused it, whose stack trace is kept; null when nothing else did.
    public AgentException(String message, Throwable cause) {
        super(message, cause);
        this.metadata = new LinkedHashMap<>();
    }

    // Adds a detail, such as "output" and what the agent printed.
    public void addMetadata(String key, String value) {
        this.metadata.put(key, value);
    }

    // Every detail, by its name.
    public Map<String, String> getMetadata() {
        return this.metadata;
    }

}
