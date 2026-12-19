package bertil.desktop.team.exceptions;

import bertil.desktop.exceptions.BadRequestException;

// Thrown when a member is given exactly the current task it already has, or its task is cleared while it has none.
public class TeamMemberCurrentTaskUnchangedException extends BadRequestException {

    // A BadRequestException, so the endpoint that changes it answers with a 400 and the message.
    public TeamMemberCurrentTaskUnchangedException(String message) {
        super(message);
    }

}
