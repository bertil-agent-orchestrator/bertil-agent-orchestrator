package bertil.orchestrator.exceptions;

// An expected error when a value breaks its rules, such as an event's text that is too long; it is a BertilBadRequestException, so WebServerService answers it with a 400 and its message.
public class BertilIllegalArgumentException extends BertilBadRequestException {

    // The message says what is wrong with the value, and it is sent to the client as is.
    public BertilIllegalArgumentException(String message) {
        super(message);
    }

}
