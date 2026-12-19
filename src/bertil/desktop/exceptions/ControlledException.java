package bertil.desktop.exceptions;

// An expected error caused by the request (such as a missing parameter); WebServerService answers it with a 400 and its message.
public class ControlledException extends BackendException {

    // The message is sent to the client as is, so it must not contain anything secret.
    public ControlledException(String message) {
        super(message);
    }

}
