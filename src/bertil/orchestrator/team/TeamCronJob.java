package bertil.orchestrator.team;

import bertil.orchestrator.cron.CronPattern;
import bertil.orchestrator.cron.CronUtil;
import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.utils.UUIDUtil;

import java.time.LocalDateTime;

// A prompt a team gets on a schedule, such as "Run the tests and report what fails." every 5 minutes.
public class TeamCronJob {

    // Every cron job ID starts with this, so it can't be mistaken for another kind of ID
    private static final String ID_PREFIX = "cron-job-";

    // "cron-job-" and a random UUID, such as "cron-job-3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11"
    private final String id;

    // What the job is called, such as "Run the tests"; shown on the team page and in the event that it was enabled or disabled
    private final String name;

    // When the job runs, such as "*/5 * * * *"
    private final CronPattern cronPattern;

    // What the team is told each time the job runs
    private final String prompt;

    // Whether the job runs when its pattern matches; a disabled one is skipped until it is enabled again. True by default.
    // Volatile, since an endpoint changes it while the cron thread reads it
    private volatile boolean enabled = true;

    // When the job last ran, in UTC like every other date in the project; null until it has run. Volatile, since the cron thread writes it while endpoints read it
    private volatile LocalDateTime lastRun = null;

    // Takes the name, the schedule and the prompt; an invalid pattern throws a BertilBadRequestException, so every job in a team has a valid one.
    public TeamCronJob(String name, CronPattern cronPattern, String prompt) throws BertilBadRequestException {
        CronUtil.validate(cronPattern);
        this.id = ID_PREFIX + UUIDUtil.generate();
        this.name = name;
        this.cronPattern = cronPattern;
        this.prompt = prompt;
    }

    // The job's unique ID, such as "cron-job-3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11".
    public String getID() {
        return this.id;
    }

    // What the job is called, such as "Run the tests".
    public String getName() {
        return this.name;
    }

    // Whether the job runs when its pattern matches.
    public boolean isEnabled() {
        return this.enabled;
    }

    // Package-private: changed through Team.setCronJobEnabled, which also adds the event that tells the team.
    void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    // When the job last ran, in UTC; null when it has not run yet.
    public LocalDateTime getLastRun() {
        return this.lastRun;
    }

    // Package-private: set by Team.addCronJobEvent, which is what running the job means.
    void setLastRun(LocalDateTime lastRun) {
        this.lastRun = lastRun;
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
