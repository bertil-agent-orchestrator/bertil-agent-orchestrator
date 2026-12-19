package bertil.desktop.web.endpoints.team;

import bertil.desktop.team.TeamPool;
import bertil.desktop.exceptions.BackendException;
import bertil.desktop.web.ConnectionData;
import bertil.desktop.web.ExchangeOutput;
import bertil.desktop.web.RequestData;

// "get-team": one team with its members, every event and its cron jobs; POST { "teamID" }.
public class GetTeamEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public GetTeamEndpoint(TeamPool pool) {
        super(pool);
    }

    // Answers the whole team: its summary, initial team prompt, members, events and cron jobs. A missing or unknown teamID gives a 400.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BackendException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");

        output.send200JSON(toFullJSON(this.findTeam(teamID)));

    }

}
