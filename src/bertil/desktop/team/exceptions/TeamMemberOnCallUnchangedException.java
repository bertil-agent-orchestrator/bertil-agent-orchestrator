package bertil.desktop.team.exceptions;

import bertil.desktop.exceptions.BadRequestException;

// Thrown when a member is put on call while it already is on call, or taken off call while it already is off call.
public class TeamMemberOnCallUnchangedException extends BadRequestException {

    // A BadRequestException, so the endpoint that changes it answers with a 400 and the message.
    public TeamMemberOnCallUnchangedException(String message) {
        super(message);
    }

}
