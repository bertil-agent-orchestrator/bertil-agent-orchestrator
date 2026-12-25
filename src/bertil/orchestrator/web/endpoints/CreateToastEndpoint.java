package bertil.orchestrator.web.endpoints;

import bertil.orchestrator.desktopnotification.DesktopNotificationService;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.systemtray.SystemTrayService;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;
import bertil.orchestrator.web.endpoints.team.AbstractTeamEndpoint;

// "create-toast": shows a toast, a small window in the bottom right corner of the screen, with the team's name, the title and the text on separate lines; POST { "teamID", "title", "text", "silent"?, "persistent"? }.
public class CreateToastEndpoint extends AbstractTeamEndpoint {

    private final SystemTrayService systemTrayService;

    // Takes the pool, to find the team the toast is from, and the service whose tray icon shows the toasts.
    public CreateToastEndpoint(TeamPool pool, SystemTrayService systemTrayService) {
        super(pool);
        this.systemTrayService = systemTrayService;
    }

    // "teamID" is the team the toast is from, whose name it shows.
    // "silent" is "true" for a toast without the system's alert sound, or "false" (the default) for one with it.
    // "persistent" is "true" for a toast that stays until the user clicks it, or "false" (the default) for one that closes by itself after a few seconds.
    // Answers "ok" once the toast is on its way to the screen. A missing or unknown teamID, a missing title or text, a "silent" or "persistent" that isn't "true" or "false", or a machine without a screen, gives a 400.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        Team team = this.findTeam(requestData.getPostData("teamID", "The team ID is missing."));
        DesktopNotificationService.ToastTitle title = new DesktopNotificationService.ToastTitle(requestData.getPostData("title", "The title is missing."));
        DesktopNotificationService.ToastText text = new DesktopNotificationService.ToastText(requestData.getPostData("text", "The text is missing."));
        Boolean silent = requestData.getOptionalPostDataAsBoolean("silent");
        Boolean persistent = requestData.getOptionalPostDataAsBoolean("persistent");

        // The title and text check their own lengths, inside showToast
        this.systemTrayService.showToast(team.getName(), title, text, silent != null && silent, persistent != null && persistent);

        output.send200String("ok");

    }

}
