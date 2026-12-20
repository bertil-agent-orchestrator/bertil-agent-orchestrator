package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// "get-all-teams": gets every team, without members or events, so the answer stays small.
public class GetAllTeamsEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public GetAllTeamsEndpoint(TeamPool pool) {
        super(pool);
    }

    // Answers { "teams": [ { id, label, workingDirectory, status, ended, maxTurns, maxConcurrentWorkers, memberCount, eventCount, totalCostUSD, totalTurns }, ... ] } in the order the teams were added.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        List<Map<String, Object>> teams = new ArrayList<>();
        for (Team team : this.pool.getTeams()) {
            teams.add(toSummaryJSON(team));
        }

        output.send200JSON(Map.of("teams", teams));

    }

}
