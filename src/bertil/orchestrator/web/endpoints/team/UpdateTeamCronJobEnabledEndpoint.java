package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.team.TeamCronJob;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

// "update-team-cron-job-enabled": enables or disables one of a team's cron jobs; a disabled one is skipped until it is enabled again.
public class UpdateTeamCronJobEnabledEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public UpdateTeamCronJobEnabledEndpoint(TeamPool pool) {
        super(pool);
    }

    // Takes the JSON body { "teamID", "cronJobID", "enabled": "true" or "false" } and answers the cron job.
    // A 400 when the job already has that value, when the team or job doesn't exist, or when the team has ended.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");
        String cronJobID = requestData.getPostData("cronJobID", "The cron job ID is missing.");
        boolean enabled = requestData.getPostDataAsBoolean("enabled", "\"enabled\" is missing.");

        Team team = this.findTeam(teamID);

        // An ended team never runs its cron jobs, so enabling or disabling one would mean nothing
        if (team.isEnded()) {
            throw new BertilBadRequestException("Team \"" + team.getLabel() + "\" has ended, so the cron job was not updated.");
        }

        TeamCronJob cronJob = team.getCronJob(cronJobID);
        if (cronJob == null) {
            throw new BertilBadRequestException("Team \"" + team.getLabel() + "\" has no cron job with the ID \"" + cronJobID + "\".");
        }

        team.setCronJobEnabled(cronJob, enabled);

        output.send200JSON(toJSON(cronJob));

    }

}
