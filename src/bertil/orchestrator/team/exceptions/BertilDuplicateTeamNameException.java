package bertil.orchestrator.team.exceptions;

import bertil.orchestrator.exceptions.BertilBadRequestException;

// Thrown when a team is added or renamed to a name another team already has, ignoring case and spaces around it.
public class BertilDuplicateTeamNameException extends BertilBadRequestException {

    // A BertilBadRequestException, so an endpoint that creates or renames a team answers it with a 400 and the message.
    public BertilDuplicateTeamNameException(String message) {
        super(message);
    }

}
