package bertil.desktop.team.exceptions;

import bertil.desktop.exceptions.BadRequestException;

// Thrown when a member is added to a team that already has its maximum number of members.
public class MaxTeamMembersReachedException extends BadRequestException {

    // A BadRequestException, so an endpoint that adds a member answers it with a 400 and the message.
    public MaxTeamMembersReachedException(String message) {
        super(message);
    }

}
