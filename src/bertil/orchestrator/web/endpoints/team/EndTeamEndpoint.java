package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

// "end-team": ends a team at once, killing the running prompt of whoever is speaking. The team and its events stay readable.
public class EndTeamEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public EndTeamEndpoint(TeamPool pool) {
        super(pool);
    }

    // Takes the JSON body { "teamID" } and answers the team's summary. Ending a team that has already ended changes nothing.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");

        Team team = this.findTeam(teamID);
        team.end();

        output.send200JSON(toSummaryJSON(team));

    }

}
