package bertil.orchestrator.log;

import bertil.claudewrapper.claude.ClaudeCodeResult;
import bertil.claudewrapper.log.LogServiceInterface;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.utils.DateUtil;
import bertil.orchestrator.utils.FileUtil;
import bertil.orchestrator.utils.StringUtil;
import org.apache.commons.lang3.exception.ExceptionUtils;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Map;

// Implements the Claude wrapper's log interface too, so everything the wrapper logs ends up in the same log file as the rest of the server.
public class LogService implements LogServiceInterface {

    private final String logFilePath;

    // Every log line goes to stdout and is also appended to logs/<sessionID>.txt (the folder is created if needed).
    public LogService(String sessionID) {
        this.logFilePath = Path.of("logs", sessionID + ".txt").toAbsolutePath().toString();
    }

    // Detail only needed when digging into a problem, such as full command lines and raw claude output. The class's simple name is the author, such as "[WebServerService]".
    @Override
    public void debug(Class<?> c, String message) {
        write("DEBUG", c.getSimpleName(), message);
    }

    // Normal events, such as the server starting or a prompt finishing.
    @Override
    public void info(Class<?> c, String message) {
        write("INFO", c.getSimpleName(), message);
    }

    // Something unexpected that the server gets past, such as a request for a missing file or a killed prompt.
    @Override
    public void warning(Class<?> c, String message) {
        write("WARNING", c.getSimpleName(), message);
    }

    // Something that failed, such as a prompt that could not run.
    @Override
    public void error(Class<?> c, String message) {
        write("ERROR", c.getSimpleName(), message);
    }

    // Logs every prompt the wrapper sends to Claude Code, with the instance's label in front, such as "[George]".
    @Override
    public void logClaudeCodeInstanceInput(String label, String prompt) {
        write("INFO", "ClaudeCodeInput", "[" + label + "] " + prompt);
    }

    // Logs every result the wrapper gets back; a failed run is a warning and shows its errors instead of an answer. The prompt suggestion follows when there is one.
    @Override
    public void logClaudeCodeInstanceOutput(String label, ClaudeCodeResult result) {
        if (result.isError()) {
            // Some failures (such as a rate limit) have no errors list and give the reason as the result text instead
            boolean hasErrors = result.getErrors() != null && !result.getErrors().isEmpty();
            write("WARNING", "ClaudeCodeOutput", "[" + label + "] error: " + (hasErrors ? result.getErrors() : result.getResult()));
        } else {
            write("INFO", "ClaudeCodeOutput", "[" + label + "] " + result.getResult());
        }
        if (result.getPromptSuggestion() != null) {
            write("INFO", "ClaudeCodePromptSuggestion", "[" + label + "] " + result.getPromptSuggestion());
        }
    }

    // Logs the full output of every claude run, tool calls and usage included, so a run can be inspected afterwards; debug, since it is long and only needed when digging.
    @Override
    public void logClaudeCodeInstanceRawResponse(String label, String json) {
        write("DEBUG", "ClaudeCodeRawResponse", "[" + label + "] " + json);
    }

    // Writes one line with the local time, so it matches the user's clock, and its level to stdout and the session's log file; synchronized so lines from different teams don't interleave in the file.
    // The line is escaped, so a message with a line break in it (such as request data) can't start a fake log line.
    private synchronized void write(String level, String author, String message) {
        String line = StringUtil.escapeControlCharacters("[" + DateUtil.toYYYYMMDDHHMMSS(DateUtil.nowLocal()) + "] [" + level + "] [" + author + "] " + message);
        System.out.println(line);
        try {
            FileUtil.appendFile(this.logFilePath, line + "\n");
        } catch (BertilException exception) {
            // Can't log this through the log file itself, so it only goes to stderr
            System.err.println("Could not write to the log file \"" + this.logFilePath + "\": " + exception.getMessage());
        }
    }

    // Starts a team's chat log with a header that says which team it is, since the folder is only named after the ID; called once, when the team is created, before its first event.
    // createdAt is in UTC, like every date in the server, but written in local time, like the times of the events.
    public void appendTeamChatHeader(String teamID, String label, String workingDirectory, LocalDateTime createdAt) {
        // The label and folder come from the request, so their line breaks are escaped; the header's own line breaks are kept, which is why the escaping isn't in appendToTeamChat itself
        this.appendToTeamChat(teamID, "Team: " + StringUtil.escapeControlCharacters(label) + "\n"
                + "Team ID: " + teamID + "\n"
                + "Working directory: " + StringUtil.escapeControlCharacters(workingDirectory) + "\n"
                + "Created: " + DateUtil.toYYYYMMDDHHMMSS(DateUtil.toLocal(createdAt)) + "\n"
                + "\n");
    }

    // Appends one event of a team's chat to logs/teams/<teamID>/chat_events.txt (the folder is created if needed), so the whole discussion can be read afterwards, also when the team is gone.
    // time is when it happened, in UTC, but written in local time, so it matches the user's clock; type is the kind of event, such as "MEMBER_MESSAGE"; author is who it is from, such as "Max (Lead developer)", or "" for none.
    public void appendTeamChat(String teamID, LocalDateTime time, String type, String author, String text) {
        // One chat event is one line, so line breaks in its text (such as a member's multi-line message) are escaped
        this.appendToTeamChat(teamID, StringUtil.escapeControlCharacters("[" + DateUtil.toYYYYMMDDHHMMSS(DateUtil.toLocal(time)) + "] [" + type + "] " + (author.isEmpty() ? "" : "[" + author + "] ") + text) + "\n");
    }

    // Appends the text as it is to the team's chat log. Synchronized, so texts don't interleave in the file. A failure is only logged, so a full disk can't stop the discussion.
    private synchronized void appendToTeamChat(String teamID, String text) {
        String path = Path.of("logs", "teams", teamID, "chat_events.txt").toAbsolutePath().toString();
        try {
            FileUtil.appendFile(path, text);
        } catch (BertilException exception) {
            this.warning(LogService.class, "Could not write to the chat log \"" + path + "\": " + exception.getMessage());
        }
    }

    // Logs a BertilException together with its metadata.
    public void exception(BertilException exception) {
        exception(exception, exception.getMetadata());
    }

    // Logs any other exception, which has no metadata.
    public void exception(Throwable exception) {
        exception(exception, null);
    }

    // Logs the exception message and stack trace once as an error, followed by any metadata.
    private void exception(Throwable exception, Map<String, String> metadata) {
        String message = ExceptionUtils.getMessage(exception) + "\n\n" + ExceptionUtils.getStackTrace(exception);
        if (metadata != null) {
            message += "\n\nmetadata:" + metadata;
        }
        this.write("ERROR", "Exception", message);
    }
}
