package bertil.desktop.team.exceptions;

import bertil.desktop.exceptions.BadRequestException;

// Thrown when a member is added to a team that already has a member with the same name, ignoring case and spaces around it.
public class DuplicateTeamMemberNameException extends BadRequestException {

    // A BadRequestException, so an endpoint that adds a member answers it with a 400 and the message.
    public DuplicateTeamMemberNameException(String message) {
        super(message);
    }

}
