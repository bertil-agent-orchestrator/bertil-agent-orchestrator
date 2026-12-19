package bertil.desktop.team.exceptions;

import bertil.desktop.exceptions.ControlledException;

// Thrown when a member is put on call while it already is on call, or taken off call while it already is off call.
public class TeamMemberOnCallUnchangedException extends ControlledException {

    // A ControlledException, so the endpoint that changes it answers with a 400 and the message.
    public TeamMemberOnCallUnchangedException(String message) {
        super(message);
    }

}
