package bertil.orchestrator.teamtemplate.exceptions;

import bertil.orchestrator.exceptions.BertilException;

// Thrown at startup when two team templates have the same id, so the server stops and the user can give one a new UUID.
public class BertilDuplicateTeamTemplateIDException extends BertilException {

    // A plain BertilException, not a bad request, since no request is involved: it stops the server like any other broken template.
    public BertilDuplicateTeamTemplateIDException(String message) {
        super(message);
    }

}
