package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.team.TeamService;
import bertil.orchestrator.utils.StringUtil;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

// "create-team": creates and starts a team with no members; they are added with create-team-member, a team from a team template is made with create-team-from-template instead.
public class CreateTeamEndpoint extends AbstractTeamEndpoint {

    private final TeamService teamService;

    // Takes the pool every team lives in and the service that creates teams.
    public CreateTeamEndpoint(TeamPool pool, TeamService teamService) {
        super(pool);
        this.teamService = teamService;
    }

    // Takes the JSON body { "name", "workingDirectory", "maxConcurrentWorkers", "initialTeamPrompt" } (initialTeamPrompt is optional; missing or blank means none) and answers the new team's summary, whose "id" the client opens next.
    // workingDirectory is the folder every member works in, such as "C:\code\my-repo"; a folder that doesn't exist gives a 400.
    // maxConcurrentWorkers is how many members may work at the same time, such as "3"; required, and anything but a whole number of at least 1 gives a 400.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        Team.TeamName name = new Team.TeamName(requestData.getPostData("name", "The name is missing."));
        // The name's own limits are checked by its type; one that is too long is a BertilIllegalArgumentException, which is a 400
        name.validate();
        // Required: a blank one counts as missing, and the message says what to send, since the front-end's input may be empty
        Team.WorkingDirectory workingDirectory = new Team.WorkingDirectory(requestData.getPostData("workingDirectory", "The working directory is missing: send the folder every member works in, such as \"C:\\code\\my-repo\"."));
        // Only the syntax; createTeam checks that the folder exists
        workingDirectory.validate();
        // Required, so whoever creates a team decides it; get-settings has the default
        int maxConcurrentWorkers = requestData.getPostDataAsInteger("maxConcurrentWorkers", "\"maxConcurrentWorkers\" is missing: send how many members may work at the same time, such as \"3\".");
        // Optional: missing or blank comes back as null, and a prompt is never null, so it becomes "" (no shared setting)
        String initialTeamPrompt = StringUtil.coalesce(requestData.getOptionalPostData("initialTeamPrompt"), "");

        Team team = this.teamService.createTeam(name, workingDirectory, initialTeamPrompt, maxConcurrentWorkers);

        output.send200JSON(toSummaryJSON(team));

    }

}
