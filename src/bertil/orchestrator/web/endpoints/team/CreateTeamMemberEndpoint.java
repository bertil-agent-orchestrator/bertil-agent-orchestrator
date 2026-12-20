package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.team.TeamMember;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.team.TeamService;
import bertil.orchestrator.utils.StringUtil;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

// "create-team-member": adds a member to a team, which adds a "joined" event. It gets the discussion so far on its first turn.
public class CreateTeamMemberEndpoint extends AbstractTeamEndpoint {

    private final TeamService teamService;

    // Takes the pool every team lives in and the service that creates members.
    public CreateTeamMemberEndpoint(TeamPool pool, TeamService teamService) {
        super(pool);
        this.teamService = teamService;
    }

    // Takes the JSON body { "teamID", "name", "title", "modelName", "modelEffort", "initialPrompt" } (name, title, modelName and modelEffort are required, such as "John Coder" and "opus"; initialPrompt is optional; missing or blank means none) and answers the team's summary.
    // A missing or blank required value, an ended team, a duplicate name, or one with its maximum of members, gives a 400.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");
        TeamMember.TeamMemberName name = new TeamMember.TeamMemberName(requestData.getPostData("name", "The name is missing."));
        // The name's own limit is checked by its type; a name that is too long is a BertilIllegalArgumentException, which is a 400
        name.validate();
        String title = requestData.getPostData("title", "The title is missing.");
        String modelName = requestData.getPostData("modelName", "The model name is missing.");
        String modelEffort = requestData.getPostData("modelEffort", "The model effort is missing.");
        // Optional: missing or blank comes back as null, and a prompt is never null, so it becomes "" (no initial prompt)
        String initialPrompt = StringUtil.coalesce(requestData.getOptionalPostData("initialPrompt"), "");

        Team team = this.findTeam(teamID);

        // Checked here, since the team itself throws an IllegalStateException for it, which would be a 500
        if (team.isEnded()) {
            throw new BertilBadRequestException("Team \"" + team.getLabel() + "\" has ended, so no member can join.");
        }

        this.teamService.createTeamMember(team, name, title, modelName, modelEffort, initialPrompt);

        output.send200JSON(toSummaryJSON(team));

    }

}
