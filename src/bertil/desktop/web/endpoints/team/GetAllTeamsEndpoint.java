package bertil.desktop.web.endpoints.team;

import bertil.desktop.team.TeamPool;
import bertil.desktop.team.Team;
import bertil.desktop.exceptions.BertilException;
import bertil.desktop.web.ConnectionData;
import bertil.desktop.web.ExchangeOutput;
import bertil.desktop.web.RequestData;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// "get-all-teams": gets every team, without members or events, so the answer stays small.
public class GetAllTeamsEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public GetAllTeamsEndpoint(TeamPool pool) {
        super(pool);
    }

    // Answers { "teams": [ { id, label, workingDirectory, status, ended, maxTurns, maxConcurrentTurns, memberCount, eventCount, totalCostUSD, totalTurns }, ... ] } in the order the teams were added.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        List<Map<String, Object>> teams = new ArrayList<>();
        for (Team team : this.pool.getTeams()) {
            teams.add(toSummaryJSON(team));
        }

        output.send200JSON(Map.of("teams", teams));

    }

}
