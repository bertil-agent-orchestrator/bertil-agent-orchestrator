package bertil.orchestrator.team.exceptions;

import bertil.orchestrator.exceptions.BertilBadRequestException;

// Thrown when a member is added to a team that already has its maximum number of members.
public class BertilMaxTeamMembersReachedException extends BertilBadRequestException {

    // A BertilBadRequestException, so an endpoint that adds a member answers it with a 400 and the message.
    public BertilMaxTeamMembersReachedException(String message) {
        super(message);
    }

}
