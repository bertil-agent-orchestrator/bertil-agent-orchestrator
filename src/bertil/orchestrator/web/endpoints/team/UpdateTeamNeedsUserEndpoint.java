package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.desktopnotification.DesktopNotificationService;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.log.LogService;
import bertil.orchestrator.systemtray.SystemTrayService;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

// "update-team-needs-user": how a member says that the team needs the user, such as for an answer or a decision, or clears it. Shown on the web pages and as a toast; it adds no event and gives nobody a turn.
public class UpdateTeamNeedsUserEndpoint extends AbstractTeamEndpoint {

    private final SystemTrayService systemTrayService;
    private final LogService logService;

    // Takes the pool every team lives in, the service that shows the toast, and the log for when it can't be shown.
    public UpdateTeamNeedsUserEndpoint(TeamPool pool, SystemTrayService systemTrayService, LogService logService) {
        super(pool);
        this.systemTrayService = systemTrayService;
        this.logService = logService;
    }

    // Takes the JSON body { "teamID", "needsUser" }, such as "Should I use Postgres or SQLite?", or "" to clear it, and answers the team's summary. A new question is also shown as a toast.
    // A 400 when needsUser is missing, when the team doesn't exist, or when it has ended.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");
        // "" is a value here (the user isn't needed), but a missing one is refused, so a misspelled key can't clear the question
        String needsUser = requestData.getPostDataOrBlank("needsUser", "\"needsUser\" is missing; send \"\" to clear it.");

        Team team = this.findTeam(teamID);

        if (team.setNeedsUser(needsUser)) {
            // With a sound and persistent, since the team waits for the user, so it stays until the user has seen it. Without a screen the question still shows on the web pages, so the call doesn't fail because of the toast
            try {
                this.systemTrayService.showToast(new DesktopNotificationService.ToastTitle(team.getLabel() + " needs you"), new DesktopNotificationService.ToastText(needsUser), false, true);
            } catch (BertilBadRequestException exception) {
                this.logService.warning(UpdateTeamNeedsUserEndpoint.class, exception.getMessage());
            }
        }

        output.send200JSON(toSummaryJSON(team));

    }

}
