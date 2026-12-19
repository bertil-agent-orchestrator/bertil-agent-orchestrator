package bertil.desktop.web.exceptions;

import bertil.desktop.exceptions.ControlledException;

public class QueryParameterNotFoundException extends ControlledException {

    // A ControlledException, so a missing query parameter is answered with a 400 and the message.
    public QueryParameterNotFoundException(String message) {
        super(message);
    }

}
