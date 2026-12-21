package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

import java.util.Map;

// "delete-team": deletes every member of a team at once (killing its claude process and its thread) and removes the team from the pool, so it is gone from the web pages and the API. Its log files in logs/teams/<teamID>/ stay.
public class DeleteTeamEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public DeleteTeamEndpoint(TeamPool pool) {
        super(pool);
    }

    // Takes the JSON body { "teamID" } and answers the team's last summary. An unknown ID, such as a team already deleted, is a 400.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");

        Team team = this.findTeam(teamID);

        // Built before deleting, while the team still has its members, so the summary shows their count and cost
        Map<String, Object> summary = toSummaryJSON(team);

        this.pool.deleteTeam(team);

        output.send200JSON(summary);

    }

}
