package bertil.orchestrator.utils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

public abstract class DateUtil {

    private static final DateTimeFormatter YYYYMMDDHHMMSS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter ISO8601_UTC = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    // The current date and time in UTC, so it does not depend on the machine's time zone.
    public static LocalDateTime nowUTC() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    // The current date and time in the machine's own time zone, such as for log lines, and for cron jobs, whose patterns are written in the user's local time.
    public static LocalDateTime nowLocal() {
        return LocalDateTime.now();
    }

    // Converts a UTC date time, such as an event's, to the machine's own time zone, with the daylight saving time of that date.
    public static LocalDateTime toLocal(LocalDateTime dateTimeUTC) {
        return dateTimeUTC.atOffset(ZoneOffset.UTC).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }

    // Formats a date time as "2026-11-16 11:54:27", as used in log lines.
    public static String toYYYYMMDDHHMMSS(LocalDateTime dateTime) {
        return dateTime.format(YYYYMMDDHHMMSS);
    }

    // Formats a UTC date time as ISO 8601 with a "Z" suffix, for example "2026-11-16T11:54:27Z", which JavaScript's Date can parse.
    public static String toISO8601UTC(LocalDateTime dateTimeUTC) {
        return dateTimeUTC.format(ISO8601_UTC);
    }

}
