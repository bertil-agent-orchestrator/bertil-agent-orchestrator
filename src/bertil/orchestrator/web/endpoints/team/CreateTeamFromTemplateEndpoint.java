package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.team.TeamService;
import bertil.orchestrator.teamtemplate.TeamTemplate;
import bertil.orchestrator.teamtemplate.TeamTemplateService;
import bertil.orchestrator.utils.StringUtil;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

// "create-team-from-template": creates a whole team from a team template (named directories, the user's first message, members and cron jobs) in one call.
public class CreateTeamFromTemplateEndpoint extends AbstractTeamEndpoint {

    private final TeamService teamService;
    private final TeamTemplateService teamTemplateService;

    // Takes the pool every team lives in, the service that creates teams and the one that has the templates.
    public CreateTeamFromTemplateEndpoint(TeamPool pool, TeamService teamService, TeamTemplateService teamTemplateService) {
        super(pool);
        this.teamService = teamService;
        this.teamTemplateService = teamTemplateService;
    }

    // Takes the JSON body { "teamTemplateID", "name", "userMessage" } and answers the new team's summary, like create-team.
    // Only teamTemplateID is required; any other value that is missing or blank means the template's own (no message for userMessage).
    // An ID that isn't a UUID, an unknown ID or a bad value gives a 400 and no team.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamTemplateID = requestData.getPostData("teamTemplateID", "The team template ID is missing.");
        // Checked before the lookup, so a value that isn't a UUID is told apart from an ID no template has
        TeamTemplateService.TeamTemplateID id = new TeamTemplateService.TeamTemplateID(teamTemplateID);
        id.validate();
        TeamTemplate template = this.teamTemplateService.getTemplateByID(id);
        if (template == null) {
            throw new BertilBadRequestException("There is no team template with the ID \"" + teamTemplateID + "\".");
        }

        // The optional values stay null when missing or blank, which keeps the template's own
        String name = requestData.getOptionalPostData("name");
        String userMessage = StringUtil.coalesce(requestData.getOptionalPostData("userMessage"), "");

        Team team = this.teamService.createTeamFromTemplate(
                template,
                name == null ? null : new Team.TeamName(name),
                userMessage
        );

        output.send200JSON(toSummaryJSON(team));

    }

}
