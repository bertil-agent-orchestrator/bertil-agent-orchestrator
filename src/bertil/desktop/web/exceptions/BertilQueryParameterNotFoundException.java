package bertil.desktop.web.exceptions;

import bertil.desktop.exceptions.BertilBadRequestException;

public class BertilQueryParameterNotFoundException extends BertilBadRequestException {

    // A BertilBadRequestException, so a missing query parameter is answered with a 400 and the message.
    public BertilQueryParameterNotFoundException(String message) {
        super(message);
    }

}
