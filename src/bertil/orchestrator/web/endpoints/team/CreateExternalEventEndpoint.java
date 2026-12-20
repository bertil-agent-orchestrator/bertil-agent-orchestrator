package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.team.TeamEvent;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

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
        TeamEvent.EventText text = new TeamEvent.EventText(requestData.getPostData("text", "The text is missing."));

        // The text's own limit is checked by its type; a text that is too long is a BertilIllegalArgumentException, which is a 400
        text.validate();

        Team team = this.findTeam(teamID);

        // Checked here, since the team itself only logs and ignores an event after it has ended
        if (team.isEnded()) {
            throw new BertilBadRequestException("Team \"" + team.getLabel() + "\" has ended, so the event was not created.");
        }

        team.addExternalEvent(source, text);

        output.send200JSON(toSummaryJSON(team));

    }

}
