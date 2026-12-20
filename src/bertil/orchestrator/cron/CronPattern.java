package bertil.orchestrator.cron;

// A schedule written as a cron pattern, such as "* * * * *" for every minute.
public class CronPattern {

    // The schedule as the five cron fields (minute, hour, day of month, month, day of week), such as "*/5 * * * *"
    private final String pattern;

    // Takes the schedule; the pattern isn't checked yet, that comes with the parser.
    public CronPattern(String pattern) {
        this.pattern = pattern;
    }

    // The schedule as a cron pattern.
    public String getPattern() {
        return this.pattern;
    }
}
