package bertil.orchestrator.web;

import bertil.orchestrator.configuration.Configuration;
import bertil.orchestrator.log.LogService;
import bertil.orchestrator.systemtray.SystemTrayService;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.team.TeamService;
import bertil.orchestrator.teamtemplate.TeamTemplateService;
import bertil.orchestrator.web.endpoints.CreateToastEndpoint;
import bertil.orchestrator.web.endpoints.GetSettingsEndpoint;
import bertil.orchestrator.web.endpoints.UptimeEndpoint;
import bertil.orchestrator.web.endpoints.team.CreateExternalEventEndpoint;
import bertil.orchestrator.web.endpoints.team.CreateTeamCronJobEndpoint;
import bertil.orchestrator.web.endpoints.team.CreateTeamMemberEndpoint;
import bertil.orchestrator.web.endpoints.team.CreateTeamEndpoint;
import bertil.orchestrator.web.endpoints.team.DeleteTeamEndpoint;
import bertil.orchestrator.web.endpoints.team.GetAllTeamsEndpoint;
import bertil.orchestrator.web.endpoints.team.GetTeamByNameEndpoint;
import bertil.orchestrator.web.endpoints.team.GetTeamEndpoint;
import bertil.orchestrator.web.endpoints.team.UpdateTeamCronJobEnabledEndpoint;
import bertil.orchestrator.web.endpoints.team.UpdateTeamCurrentTaskEndpoint;
import bertil.orchestrator.web.endpoints.team.UpdateTeamNameEndpoint;
import bertil.orchestrator.web.endpoints.team.UpdateTeamMemberCurrentTaskEndpoint;
import bertil.orchestrator.web.endpoints.team.UpdateTeamMemberOnCallEndpoint;
import bertil.orchestrator.web.endpoints.team.UpdateTeamNeedsUserEndpoint;
import bertil.orchestrator.web.endpoints.teamtemplate.GetAllTeamTemplatesEndpoint;
import bertil.orchestrator.web.endpoints.teamtemplate.GetTeamTemplateByNameEndpoint;

import java.util.HashMap;
import java.util.Map;

// All endpoints, by the name in the "method" query parameter (such as "/?method=uptime"). A request without "method" is looked up as a static file instead.
public class EndpointsService {

    private final Map<String, AbstractEndpoint> endpoints;

    // Registers every endpoint by its method name, handing each the services it needs; add new endpoints here.
    public EndpointsService(Configuration configuration, LogService logService, TeamPool pool, TeamService teamService, TeamTemplateService teamTemplateService, SystemTrayService systemTrayService) {
        this.endpoints = new HashMap<>();
        this.endpoints.put("uptime", new UptimeEndpoint());
        this.endpoints.put("get-settings", new GetSettingsEndpoint(configuration));
        // Shows a toast in the top right corner of the screen
        this.endpoints.put("create-toast", new CreateToastEndpoint(systemTrayService));
        // The teams in the pool: create them, get them, create members and external events in them, and end them
        this.endpoints.put("create-team", new CreateTeamEndpoint(pool, teamService));
        this.endpoints.put("get-all-teams", new GetAllTeamsEndpoint(pool));
        this.endpoints.put("get-team", new GetTeamEndpoint(pool));
        this.endpoints.put("get-team-by-name", new GetTeamByNameEndpoint(pool));
        this.endpoints.put("update-team-name", new UpdateTeamNameEndpoint(pool));
        this.endpoints.put("update-team-current-task", new UpdateTeamCurrentTaskEndpoint(pool));
        this.endpoints.put("update-team-needs-user", new UpdateTeamNeedsUserEndpoint(pool, systemTrayService, logService));
        this.endpoints.put("create-team-member", new CreateTeamMemberEndpoint(pool, teamService));
        this.endpoints.put("update-team-member-on-call", new UpdateTeamMemberOnCallEndpoint(pool));
        this.endpoints.put("update-team-member-current-task", new UpdateTeamMemberCurrentTaskEndpoint(pool));
        this.endpoints.put("create-external-event", new CreateExternalEventEndpoint(pool));
        this.endpoints.put("create-team-cron-job", new CreateTeamCronJobEndpoint(pool));
        this.endpoints.put("update-team-cron-job-enabled", new UpdateTeamCronJobEnabledEndpoint(pool));
        this.endpoints.put("delete-team", new DeleteTeamEndpoint(pool));
        // The team templates read from templates/teams/ at startup
        this.endpoints.put("get-all-team-templates", new GetAllTeamTemplatesEndpoint(teamTemplateService));
        this.endpoints.put("get-team-template-by-name", new GetTeamTemplateByNameEndpoint(teamTemplateService));
    }

    // The endpoint for the method name, such as "uptime", or null when there is none.
    public AbstractEndpoint getByMethod(String method) {
        return this.endpoints.get(method);
    }

}
