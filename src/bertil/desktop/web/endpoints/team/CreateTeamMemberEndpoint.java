package bertil.desktop.web.endpoints.team;

import bertil.desktop.team.TeamPool;
import bertil.desktop.team.TeamService;
import bertil.desktop.team.Team;
import bertil.desktop.exceptions.BertilException;
import bertil.desktop.exceptions.BadRequestException;
import bertil.desktop.web.ConnectionData;
import bertil.desktop.web.ExchangeOutput;
import bertil.desktop.utils.StringUtil;
import bertil.desktop.web.RequestData;

// "create-team-member": adds a member to a team, which adds a "joined" event. It gets the discussion so far on its first turn.
public class CreateTeamMemberEndpoint extends AbstractTeamEndpoint {

    private final TeamService teamService;

    // Takes the pool every team lives in and the service that creates members.
    public CreateTeamMemberEndpoint(TeamPool pool, TeamService teamService) {
        super(pool);
        this.teamService = teamService;
    }

    // Takes the JSON body { "teamID", "name", "title", "modelName", "modelEffort", "initialPrompt", "currentTask" } (name, title, modelName and modelEffort are required, such as "John Coder" and "opus"; initialPrompt and currentTask are optional; missing or blank means none) and answers the team's summary.
    // A missing or blank required value, an ended team, a duplicate name, or one with its maximum of members, gives a 400.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");
        String name = requestData.getPostData("name", "The name is missing.");
        String title = requestData.getPostData("title", "The title is missing.");
        String modelName = requestData.getPostData("modelName", "The model name is missing.");
        String modelEffort = requestData.getPostData("modelEffort", "The model effort is missing.");
        // Optional: missing or blank comes back as null, and a prompt is never null, so it becomes "" (no initial prompt)
        String initialPrompt = StringUtil.coalesce(requestData.getOptionalPostData("initialPrompt"), "");
        // Optional in the same way: what the member should start working on
        String currentTask = StringUtil.coalesce(requestData.getOptionalPostData("currentTask"), "");

        Team team = this.findTeam(teamID);

        // Checked here, since the team itself throws an IllegalStateException for it, which would be a 500
        if (team.isEnded()) {
            throw new BadRequestException("Team \"" + team.getLabel() + "\" has ended, so no member can join.");
        }

        this.teamService.createTeamMember(team, name, title, modelName, modelEffort, initialPrompt, currentTask);

        output.send200JSON(toSummaryJSON(team));

    }

}
