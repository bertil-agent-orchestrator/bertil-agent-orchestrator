package bertil.desktop.web;

import bertil.desktop.configuration.Configuration;
import bertil.desktop.log.LogService;
import bertil.desktop.systemtray.SystemTrayService;
import bertil.desktop.team.TeamPool;
import bertil.desktop.team.TeamService;
import bertil.desktop.teamtemplate.TeamTemplateService;
import bertil.desktop.web.endpoints.CreateToastEndpoint;
import bertil.desktop.web.endpoints.GetSettingsEndpoint;
import bertil.desktop.web.endpoints.UptimeEndpoint;
import bertil.desktop.web.endpoints.team.CreateExternalEventEndpoint;
import bertil.desktop.web.endpoints.team.CreateTeamCronJobEndpoint;
import bertil.desktop.web.endpoints.team.CreateTeamMemberEndpoint;
import bertil.desktop.web.endpoints.team.CreateTeamEndpoint;
import bertil.desktop.web.endpoints.team.EndTeamEndpoint;
import bertil.desktop.web.endpoints.team.GetAllTeamsEndpoint;
import bertil.desktop.web.endpoints.team.GetTeamEndpoint;
import bertil.desktop.web.endpoints.team.UpdateTeamCronJobEnabledEndpoint;
import bertil.desktop.web.endpoints.team.UpdateTeamCurrentTaskEndpoint;
import bertil.desktop.web.endpoints.team.UpdateTeamMemberCurrentTaskEndpoint;
import bertil.desktop.web.endpoints.team.UpdateTeamMemberOnCallEndpoint;
import bertil.desktop.web.endpoints.team.UpdateTeamNeedsUserEndpoint;
import bertil.desktop.web.endpoints.teamtemplate.GetAllTeamTemplatesEndpoint;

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
        // Shows a toast through the icon in the system tray
        this.endpoints.put("create-toast", new CreateToastEndpoint(systemTrayService));
        // The teams in the pool: create them, get them, create members and external events in them, and end them
        this.endpoints.put("create-team", new CreateTeamEndpoint(pool, teamService));
        this.endpoints.put("get-all-teams", new GetAllTeamsEndpoint(pool));
        this.endpoints.put("get-team", new GetTeamEndpoint(pool));
        this.endpoints.put("update-team-current-task", new UpdateTeamCurrentTaskEndpoint(pool));
        this.endpoints.put("update-team-needs-user", new UpdateTeamNeedsUserEndpoint(pool, systemTrayService, logService));
        this.endpoints.put("create-team-member", new CreateTeamMemberEndpoint(pool, teamService));
        this.endpoints.put("update-team-member-on-call", new UpdateTeamMemberOnCallEndpoint(pool));
        this.endpoints.put("update-team-member-current-task", new UpdateTeamMemberCurrentTaskEndpoint(pool));
        this.endpoints.put("create-external-event", new CreateExternalEventEndpoint(pool));
        this.endpoints.put("create-team-cron-job", new CreateTeamCronJobEndpoint(pool));
        this.endpoints.put("update-team-cron-job-enabled", new UpdateTeamCronJobEnabledEndpoint(pool));
        this.endpoints.put("end-team", new EndTeamEndpoint(pool));
        // The team templates read from templates/teams/ at startup
        this.endpoints.put("get-all-team-templates", new GetAllTeamTemplatesEndpoint(teamTemplateService));
    }

    // The endpoint for the method name, such as "uptime", or null when there is none.
    public AbstractEndpoint getByMethod(String method) {
        return this.endpoints.get(method);
    }

}
