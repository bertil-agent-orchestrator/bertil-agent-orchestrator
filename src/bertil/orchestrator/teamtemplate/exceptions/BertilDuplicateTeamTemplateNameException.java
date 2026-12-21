package bertil.orchestrator.teamtemplate.exceptions;

import bertil.orchestrator.exceptions.BertilException;

// Thrown at startup when two team templates have the same name, ignoring case and spaces around it, so the server stops and the user can rename one.
public class BertilDuplicateTeamTemplateNameException extends BertilException {

    // A plain BertilException, not a bad request, since no request is involved: it stops the server like any other broken template.
    public BertilDuplicateTeamTemplateNameException(String message) {
        super(message);
    }

}
