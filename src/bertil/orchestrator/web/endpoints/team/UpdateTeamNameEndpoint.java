package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

// "update-team-name": renames a team. Only its name changes: it adds no event and gives nobody a turn.
public class UpdateTeamNameEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public UpdateTeamNameEndpoint(TeamPool pool) {
        super(pool);
    }

    // Takes the JSON body { "teamID", "name" }, such as "Kenya in March", and answers the team's summary. A missing, too short or too long name, a name another team has, or an unknown team, gives a 400.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");
        // Trimmed and never blank, so get-team-by-name finds the team by what the user sees; its own limits are checked by its type, a 400 when it is too long
        Team.TeamName name = new Team.TeamName(requestData.getPostData("name", "The name is missing."));
        name.validate();

        Team team = this.findTeam(teamID);

        this.pool.renameTeam(team, name);

        output.send200JSON(toSummaryJSON(team));

    }

}
