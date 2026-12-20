package bertil.orchestrator.team.exceptions;

import bertil.orchestrator.exceptions.BertilBadRequestException;

// Thrown when a member is put on call while it already is on call, or taken off call while it already is off call.
public class BertilTeamMemberOnCallUnchangedException extends BertilBadRequestException {

    // A BertilBadRequestException, so the endpoint that changes it answers with a 400 and the message.
    public BertilTeamMemberOnCallUnchangedException(String message) {
        super(message);
    }

}
