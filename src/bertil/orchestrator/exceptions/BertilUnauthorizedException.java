package bertil.orchestrator.exceptions;

// An expected error when the request does not prove it may use the server, such as a missing or wrong token; WebServerService answers it with a 401 and its message, and logs only the source address.
public class BertilUnauthorizedException extends BertilException {

    // The message is sent to the client as is, so it must never contain the token or any part of it.
    public BertilUnauthorizedException(String message) {
        super(message);
    }

}
