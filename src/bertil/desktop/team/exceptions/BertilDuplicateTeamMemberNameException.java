package bertil.desktop.team.exceptions;

import bertil.desktop.exceptions.BertilBadRequestException;

// Thrown when a member is added to a team that already has a member with the same name, ignoring case and spaces around it.
public class BertilDuplicateTeamMemberNameException extends BertilBadRequestException {

    // A BertilBadRequestException, so an endpoint that adds a member answers it with a 400 and the message.
    public BertilDuplicateTeamMemberNameException(String message) {
        super(message);
    }

}
