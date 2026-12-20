package bertil.orchestrator.web;

import bertil.orchestrator.exceptions.BertilBadRequestException;

import java.util.Locale;

public enum RequestMethod {

    HEAD,
    GET,
    POST,
    OPTIONS;

    // The request method for an HTTP method name (ignoring case); any other method is answered with a 400.
    public static RequestMethod get(String s) throws BertilBadRequestException {
        // Locale.ROOT, so a machine set to a language such as Turkish (where "i" doesn't become "I") still reads the method
        switch (s.toUpperCase(Locale.ROOT)) {
            case "HEAD": {
                return RequestMethod.HEAD;
            }
            case "GET": {
                return RequestMethod.GET;
            }
            case "POST": {
                return RequestMethod.POST;
            }
            case "OPTIONS": {
                return RequestMethod.OPTIONS;
            }
        }
        throw new BertilBadRequestException("Unknown request method \"" + s + "\".");
    }

}
