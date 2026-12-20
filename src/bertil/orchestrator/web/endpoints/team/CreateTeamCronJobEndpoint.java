package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.cron.CronPattern;
import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.team.TeamCronJob;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

// "create-team-cron-job": adds a cron job to a team, so the team gets the job's prompt whenever its pattern matches the local time.
public class CreateTeamCronJobEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public CreateTeamCronJobEndpoint(TeamPool pool) {
        super(pool);
    }

    // Takes the JSON body { "teamID", "name", "pattern", "prompt" }, where name is a short name such as "Report weather", and answers the team's summary. An invalid pattern or an ended team gives a 400.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");
        String name = requestData.getPostData("name", "The name is missing.");
        String pattern = requestData.getPostData("pattern", "The cron pattern is missing.");
        String prompt = requestData.getPostData("prompt", "The prompt is missing.");

        Team team = this.findTeam(teamID);

        // An ended team never runs its cron jobs, so adding one is the client's mistake
        if (team.isEnded()) {
            throw new BertilBadRequestException("Team \"" + team.getLabel() + "\" has ended, so it can't get a cron job.");
        }

        // TeamCronJob checks the pattern and throws a BertilBadRequestException (a 400) when it is invalid
        team.addCronJob(new TeamCronJob(name, new CronPattern(pattern), prompt));

        output.send200JSON(toSummaryJSON(team));

    }

}
