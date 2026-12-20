package bertil.desktop.team;

import bertil.desktop.cron.CronPattern;
import bertil.desktop.cron.CronUtil;
import bertil.desktop.exceptions.BertilBadRequestException;

// A prompt a team gets on a schedule, such as "Run the tests and report what fails." every 5 minutes.
public class TeamCronJob {

    // When the job runs, such as "*/5 * * * *"
    private final CronPattern cronPattern;

    // What the team is told each time the job runs
    private final String prompt;

    // Takes the schedule and the prompt; an invalid pattern throws a BertilBadRequestException, so every job in a team has a valid one.
    public TeamCronJob(CronPattern cronPattern, String prompt) throws BertilBadRequestException {
        CronUtil.validate(cronPattern);
        this.cronPattern = cronPattern;
        this.prompt = prompt;
    }

    // When the job runs.
    public CronPattern getCronPattern() {
        return this.cronPattern;
    }

    // What the team is told each time the job runs.
    public String getPrompt() {
        return this.prompt;
    }
}
