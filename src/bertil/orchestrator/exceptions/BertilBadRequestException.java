package bertil.orchestrator.exceptions;

// An expected error caused by the request (such as a missing parameter); WebServerService answers it with a 400 and its message, and doesn't log it.
public class BertilBadRequestException extends BertilException {

    // The message is sent to the client as is, so it must not contain anything secret.
    public BertilBadRequestException(String message) {
        super(message);
    }

}
