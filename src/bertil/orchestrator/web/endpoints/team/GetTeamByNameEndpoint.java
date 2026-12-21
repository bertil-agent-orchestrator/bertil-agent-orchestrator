package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

import java.util.LinkedHashMap;
import java.util.Map;

// "get-team-by-name": a team's ID by its name (such as a template's name for an auto-created team); POST { "name" }.
public class GetTeamByNameEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public GetTeamByNameEndpoint(TeamPool pool) {
        super(pool);
    }

    // Answers { "teamID" } for the team with the name, ignoring case and spaces around it; names are unique, so there is at most one. A missing name, or no team with it, gives a 400.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String name = requestData.getPostData("name", "The name is missing.");

        Team team = this.pool.getTeamByName(name);
        if (team == null) {
            throw new BertilBadRequestException("There is no team called \"" + name + "\".");
        }

        Map<String, Object> json = new LinkedHashMap<>();
        json.put("teamID", team.getID());
        output.send200JSON(json);

    }

}
