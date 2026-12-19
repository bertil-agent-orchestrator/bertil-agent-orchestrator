package bertil.desktop.web.endpoints.team;

import bertil.desktop.team.TeamPool;
import bertil.desktop.team.Team;
import bertil.desktop.exceptions.BackendException;
import bertil.desktop.web.ConnectionData;
import bertil.desktop.web.ExchangeOutput;
import bertil.desktop.web.RequestData;

// "end-team": ends a team at once, killing the claude process of whoever is speaking. The team and its events stay readable.
public class EndTeamEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public EndTeamEndpoint(TeamPool pool) {
        super(pool);
    }

    // Takes the JSON body { "teamID" } and answers the team's summary. Ending a team that has already ended changes nothing.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BackendException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");

        Team team = this.findTeam(teamID);
        team.end();

        output.send200JSON(toSummaryJSON(team));

    }

}
