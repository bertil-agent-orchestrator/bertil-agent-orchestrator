package bertil.desktop.web.endpoints.teamtemplate;

import bertil.desktop.exceptions.BackendException;
import bertil.desktop.teamtemplate.TeamTemplateService;
import bertil.desktop.web.AbstractEndpoint;
import bertil.desktop.web.ConnectionData;
import bertil.desktop.web.ExchangeOutput;
import bertil.desktop.web.RequestData;

import java.util.LinkedHashMap;
import java.util.Map;

// "get-all-team-templates": every team template, with its members and cron jobs, read from templates/teams/ at startup.
public class GetAllTeamTemplatesEndpoint extends AbstractEndpoint {

    private final TeamTemplateService teamTemplateService;

    // Takes the service that holds the templates.
    public GetAllTeamTemplatesEndpoint(TeamTemplateService teamTemplateService) {
        this.teamTemplateService = teamTemplateService;
    }

    // Answers { "teamTemplates": [ { "name", "prompt", "members": [ { "name", "prompt" }, ... ], "cronJobs": [ { "pattern", "prompt" }, ... ] }, ... ] }.
    // A TeamTemplate is a plain data model of strings, so Gson can write it as it is, unlike the teams.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BackendException {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("teamTemplates", this.teamTemplateService.getTemplates());
        output.send200JSON(json);
    }

}
