package bertil.desktop.web.endpoints.team;

import bertil.desktop.exceptions.BertilBadRequestException;
import bertil.desktop.exceptions.BertilException;
import bertil.desktop.team.Team;
import bertil.desktop.team.TeamPool;
import bertil.desktop.web.ConnectionData;
import bertil.desktop.web.ExchangeOutput;
import bertil.desktop.web.RequestData;

// "create-external-event": creates an event from outside the discussion, such as a message from the user, which every member gets on its next turn.
public class CreateExternalEventEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public CreateExternalEventEndpoint(TeamPool pool) {
        super(pool);
    }

    // Takes the JSON body { "teamID", "source", "text" }, such as { "source": "User", "text": "Steve, what's left?" }, and answers the team's summary.
    // The members find it on their next tick. A team that has ended gives a 400, since the event would never reach anyone.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        // All three are required; a missing or blank value gives a 400 with the message
        String teamID = requestData.getPostData("teamID", "The team ID is missing.");
        String source = requestData.getPostData("source", "The source is missing.");
        String text = requestData.getPostData("text", "The text is missing.");

        Team team = this.findTeam(teamID);

        // Checked here, since the team itself only logs and ignores an event after it has ended
        if (team.isEnded()) {
            throw new BertilBadRequestException("Team \"" + team.getLabel() + "\" has ended, so the event was not created.");
        }

        team.addExternalEvent(source, text);

        output.send200JSON(toSummaryJSON(team));

    }

}
