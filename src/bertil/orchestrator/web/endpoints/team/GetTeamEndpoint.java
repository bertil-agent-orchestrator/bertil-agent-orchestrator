package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

// "get-team": one team with its members, every event and its cron jobs; POST { "teamID" }.
public class GetTeamEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public GetTeamEndpoint(TeamPool pool) {
        super(pool);
    }

    // Answers the whole team: its summary, initial team prompt, members, events and cron jobs. A missing or unknown teamID gives a 400.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");

        output.send200JSON(toFullJSON(this.findTeam(teamID)));

    }

}
