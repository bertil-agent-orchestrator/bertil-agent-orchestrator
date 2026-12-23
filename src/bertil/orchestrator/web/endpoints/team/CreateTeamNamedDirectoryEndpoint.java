package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.team.TeamNamedDirectory;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.team.TeamService;
import bertil.orchestrator.utils.StringUtil;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

import java.util.LinkedHashMap;
import java.util.Map;

// "create-team-named-directory": adds a named directory to a team, so every member's prompt names it and its agent may work in it (claude's --add-dir).
public class CreateTeamNamedDirectoryEndpoint extends AbstractTeamEndpoint {

    private final TeamService teamService;

    // Takes the pool every team lives in and the service that creates teams and their parts.
    public CreateTeamNamedDirectoryEndpoint(TeamPool pool, TeamService teamService) {
        super(pool);
        this.teamService = teamService;
    }

    // Takes the JSON body { "teamID", "name", "directory", "description" } (description is optional) and answers the new named directory { "name", "directory" (absolute), "description" }.
    // name is the short label the prompts use, such as "app"; directory must exist (a relative one is read from the team's working directory), such as "app/".
    // A 400 when the team already has members (add the named directories first), has one with that name (ignoring case), has 24, or the directory doesn't exist.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");
        String name = requestData.getPostData("name", "The name is missing: send the short label the prompts use, such as \"app\".");
        String directory = requestData.getPostData("directory", "The directory is missing: send the directory it stands for, such as \"app/\".");
        // Optional: missing or blank means none, and a description is never null
        String description = StringUtil.coalesce(requestData.getOptionalPostData("description"), "");

        Team team = this.findTeam(teamID);
        TeamNamedDirectory namedDirectory = this.teamService.createTeamNamedDirectory(team, name, directory, description);

        Map<String, Object> json = new LinkedHashMap<>();
        json.put("name", namedDirectory.getName());
        json.put("directory", namedDirectory.getDirectory());
        json.put("description", namedDirectory.getDescription());
        output.send200JSON(json);

    }

}
