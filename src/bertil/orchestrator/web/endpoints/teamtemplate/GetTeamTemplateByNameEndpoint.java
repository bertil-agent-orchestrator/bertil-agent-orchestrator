package bertil.orchestrator.web.endpoints.teamtemplate;

import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.teamtemplate.TeamTemplate;
import bertil.orchestrator.teamtemplate.TeamTemplateService;
import bertil.orchestrator.web.AbstractEndpoint;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

// "get-team-template-by-name": one team template by its name, with its members and cron jobs; POST { "name" }.
public class GetTeamTemplateByNameEndpoint extends AbstractEndpoint {

    private final TeamTemplateService teamTemplateService;

    // Takes the service that holds the templates.
    public GetTeamTemplateByNameEndpoint(TeamTemplateService teamTemplateService) {
        this.teamTemplateService = teamTemplateService;
    }

    // Answers the template with the name, ignoring case and spaces around it, the same way get-all-team-templates writes each one; template names are unique, so there is at most one.
    // A missing name, or no template with it, gives a 400.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String name = requestData.getPostData("name", "The name is missing.");

        TeamTemplate template = this.teamTemplateService.getTemplateByName(name);
        if (template == null) {
            throw new BertilBadRequestException("There is no team template called \"" + name + "\".");
        }

        // A TeamTemplate is a plain data model of strings, so Gson can write it as it is, like get-all-team-templates does
        output.send200JSON(template);

    }

}
