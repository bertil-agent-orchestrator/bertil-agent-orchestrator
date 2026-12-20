package bertil.orchestrator.cron;

import bertil.orchestrator.exceptions.BertilBadRequestException;

import java.time.LocalDateTime;

// Tells whether a time matches a cron pattern, to the minute.
// Supports the five standard fields, each as "*", a number, a range ("1-5"), a list ("1,15") or a step ("*/5", "10-30/5").
public abstract class CronUtil {

    // Checks that the pattern is valid, such as before a job is saved; an invalid pattern throws a BertilBadRequestException.
    public static void validate(CronPattern cronPattern) throws BertilBadRequestException {
        // Parsing every field is the check: each one throws when it is invalid
        final String[] fields = splitFields(cronPattern);
        parseField(fields[0], 0, 59);
        parseField(fields[1], 0, 23);
        parseField(fields[2], 1, 31);
        parseField(fields[3], 1, 12);
        parseField(fields[4], 0, 7);
    }

    // Whether the time's minute matches the pattern; seconds are ignored. An invalid pattern throws a BertilBadRequestException.
    public static boolean matches(CronPattern cronPattern, LocalDateTime time) throws BertilBadRequestException {
        final String[] fields = splitFields(cronPattern);

        // Parse every field first, so an invalid pattern is always refused, whatever the time
        final boolean[] minutes = parseField(fields[0], 0, 59);
        final boolean[] hours = parseField(fields[1], 0, 23);
        final boolean[] daysOfMonth = parseField(fields[2], 1, 31);
        final boolean[] months = parseField(fields[3], 1, 12);
        final boolean[] daysOfWeek = parseField(fields[4], 0, 7);

        // Minute, hour and month must always match
        if (!minutes[time.getMinute()] || !hours[time.getHour()] || !months[time.getMonthValue()]) {
            return false;
        }

        // Java counts Monday as 1 and Sunday as 7; cron counts Sunday as 0 or 7, so 7 is checked as well
        final int dayOfWeek = time.getDayOfWeek().getValue() % 7;
        final boolean dayOfMonthMatches = daysOfMonth[time.getDayOfMonth()];
        final boolean dayOfWeekMatches = daysOfWeek[dayOfWeek] || (dayOfWeek == 0 && daysOfWeek[7]);

        // Like standard cron: when both day fields are restricted, either one is enough; when one is "*", only the other counts
        if (!fields[2].equals("*") && !fields[4].equals("*")) {
            return dayOfMonthMatches || dayOfWeekMatches;
        }
        return dayOfMonthMatches && dayOfWeekMatches;
    }

    // Splits the pattern into its five fields on any whitespace; any other number of fields throws a BertilBadRequestException.
    private static String[] splitFields(CronPattern cronPattern) throws BertilBadRequestException {
        final String[] fields = cronPattern.getPattern().trim().split("\\s+");
        if (fields.length != 5) {
            throw new BertilBadRequestException("A cron pattern needs 5 fields, but \"" + cronPattern.getPattern() + "\" has " + fields.length + ".");
        }
        return fields;
    }

    // Parses one field into an array where index i is true when value i matches; indexes below min stay false.
    private static boolean[] parseField(String field, int min, int max) throws BertilBadRequestException {
        final boolean[] values = new boolean[max + 1];

        // A field is a comma-separated list of parts, each a "*", a number or a range, with an optional "/step"
        for (final String part : field.split(",", -1)) {
            final String[] rangeAndStep = part.split("/", -1);
            if (rangeAndStep.length > 2) {
                throw new BertilBadRequestException("Invalid cron field \"" + field + "\".");
            }

            // The step defaults to 1, that is, every value in the range
            final int step = rangeAndStep.length == 2 ? parseNumber(rangeAndStep[1], 1, max, field) : 1;

            // Work out the range the part covers: "*" is everything, "a-b" is a to b, and a lone number is just that number (or from it to max with a step)
            final String range = rangeAndStep[0];
            final int from;
            final int to;
            if (range.equals("*")) {
                from = min;
                to = max;
            } else if (range.contains("-")) {
                final String[] bounds = range.split("-", -1);
                if (bounds.length != 2) {
                    throw new BertilBadRequestException("Invalid cron field \"" + field + "\".");
                }
                from = parseNumber(bounds[0], min, max, field);
                to = parseNumber(bounds[1], min, max, field);
                if (from > to) {
                    throw new BertilBadRequestException("Invalid cron range \"" + range + "\" in \"" + field + "\".");
                }
            } else {
                from = parseNumber(range, min, max, field);
                to = rangeAndStep.length == 2 ? max : from;
            }

            // Mark every step-th value in the range
            for (int value = from; value <= to; value += step) {
                values[value] = true;
            }
        }

        return values;
    }

    // Parses a whole number between min and max; anything else throws a BertilBadRequestException naming the field.
    private static int parseNumber(String text, int min, int max, String field) throws BertilBadRequestException {
        // Only plain digits, so signs, spaces and names like "MON" are refused
        if (!text.matches("\\d{1,2}")) {
            throw new BertilBadRequestException("Invalid number \"" + text + "\" in cron field \"" + field + "\".");
        }
        final int number = Integer.parseInt(text);
        if (number < min || number > max) {
            throw new BertilBadRequestException("The number " + number + " in cron field \"" + field + "\" must be between " + min + " and " + max + ".");
        }
        return number;
    }

}
