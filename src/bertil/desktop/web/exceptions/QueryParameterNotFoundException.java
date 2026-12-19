package bertil.desktop.web.exceptions;

import bertil.desktop.exceptions.BadRequestException;

public class QueryParameterNotFoundException extends BadRequestException {

    // A BadRequestException, so a missing query parameter is answered with a 400 and the message.
    public QueryParameterNotFoundException(String message) {
        super(message);
    }

}
