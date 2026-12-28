package bertil.orchestrator.web.endpoints.teamtemplate;

import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.teamtemplate.TeamTemplateService;
import bertil.orchestrator.web.AbstractEndpoint;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

import java.util.LinkedHashMap;
import java.util.Map;

// "get-all-team-templates": every team template, with its members and cron jobs, read from team_templates/ at startup.
public class GetAllTeamTemplatesEndpoint extends AbstractEndpoint {

    private final TeamTemplateService teamTemplateService;

    // Takes the service that holds the templates.
    public GetAllTeamTemplatesEndpoint(TeamTemplateService teamTemplateService) {
        this.teamTemplateService = teamTemplateService;
    }

    // Answers { "teamTemplates": [ { "id", "name", "prompt", "workingDirectory", "maxConcurrentWorkers", "namedDirectories": [ { "name", "directory", "description" }, ... ], "members": [ { "name", "title", "modelName", "modelEffort", "ttsEnabled", "prompt" }, ... ], "cronJobs": [ { "name", "pattern", "prompt" }, ... ] }, ... ] }.
    // A TeamTemplate is a plain data model, so Gson can write it as it is, unlike the teams.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("teamTemplates", this.teamTemplateService.getTemplates());
        output.send200JSON(json);
    }

}
