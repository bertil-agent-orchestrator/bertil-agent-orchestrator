package bertil.agentinstance.claude;

import bertil.agentinstance.AgentException;
import bertil.agentinstance.AgentInstance;
import bertil.agentinstance.AgentResult;
import bertil.agentinstance.AgentStatus;
import bertil.claudewrapper.claude.ClaudeCodeInstance;
import bertil.claudewrapper.claude.ClaudeCodeResult;
import bertil.claudewrapper.exceptions.BertilException;
import bertil.claudewrapper.log.LogServiceInterface;
import bertil.claudewrapper.process.ProcessService;
import bertil.claudewrapper.utils.StringUtil;

import java.util.List;
import java.util.Map;

// Claude Code as an AgentInstance: passes every call on to a ClaudeCodeInstance and turns its results, statuses and exceptions into the agent-neutral ones.
// An adapter rather than ClaudeCodeInstance implementing the interface itself, since the wrapper is a copy of its own project and must not depend on this one.
public class ClaudeAgentInstance implements AgentInstance {

    private final ClaudeCodeInstance claudeCodeInstance;

    // Kept here, since the wrapper has no getters for them
    private final String modelName;
    private final String modelEffort;

    // The suggestion that came with the last answered prompt, "" for none; volatile, since other threads read it while prompt() runs
    private volatile String promptSuggestion = "";

    // Takes the same as ClaudeCodeInstance, which describes each one; nothing runs until the first prompt.
    public ClaudeAgentInstance(
            LogServiceInterface logService,
            ProcessService processService,
            String label,
            String workingDirectory,
            String modelName,
            String modelEffort,
            int maxTurns,
            double maxBudgetUSD,
            String settingsFilePath,
            String initialSystemPrompt,
            List<String> additionalDirectories,
            Map<String, String> environmentVariables
    ) {
        this.modelName = modelName;
        this.modelEffort = modelEffort;
        this.claudeCodeInstance = new ClaudeCodeInstance(
                logService,
                processService,
                label,
                workingDirectory,
                modelName,
                modelEffort,
                maxTurns,
                maxBudgetUSD,
                settingsFilePath,
                initialSystemPrompt,
                additionalDirectories,
                environmentVariables
        );
    }

    // Runs claude once and blocks until it has answered.
    @Override
    public AgentResult prompt(String prompt) throws AgentException {
        ClaudeCodeResult result;
        try {
            result = this.claudeCodeInstance.prompt(prompt);
        } catch (BertilException exception) {
            // The metadata is kept, such as the output of a failed run
            AgentException agentException = new AgentException(exception.getMessage(), exception);
            exception.getMetadata().forEach(agentException::addMetadata);
            throw agentException;
        }
        // Replaced on every answer, so a prompt without a suggestion clears the old one; the wrapper's null becomes ""
        this.promptSuggestion = StringUtil.coalesce(result.getPromptSuggestion(), "");
        return new AgentResult(result.isError(), toText(result));
    }

    // The next prompt Claude Code predicts the user will write, from the last answered prompt; "" for none.
    @Override
    public String getPromptSuggestion() {
        return this.promptSuggestion;
    }

    // The answer, or for a failed run its reason: claude gives it as the result text (such as a rate limit), or else in its errors list (such as hitting its own limits).
    private static String toText(ClaudeCodeResult result) {
        String text = result.getResult();
        boolean isBlank = text == null || text.isBlank();
        if (result.isError() && isBlank && result.getErrors() != null) {
            return String.join(" ", result.getErrors());
        }
        return text;
    }

    @Override
    public String getLabel() {
        return this.claudeCodeInstance.getLabel();
    }

    @Override
    public String getWorkingDirectory() {
        return this.claudeCodeInstance.getWorkingDirectory();
    }

    @Override
    public String getModelName() {
        return this.modelName;
    }

    @Override
    public String getModelEffort() {
        return this.modelEffort;
    }

    // Claude Code's session ID, which "claude --resume" takes; the wrapper's null before the first answer becomes "".
    @Override
    public String getSessionID() {
        String sessionID = this.claudeCodeInstance.getSessionID();
        return sessionID == null ? "" : sessionID;
    }

    // A switch with every status, so a new one in the wrapper is a compile error here instead of a failure while running.
    @Override
    public AgentStatus getStatus() {
        return switch (this.claudeCodeInstance.getStatus()) {
            case IDLE -> AgentStatus.IDLE;
            case WORKING -> AgentStatus.WORKING;
            case KILLED -> AgentStatus.KILLED;
        };
    }

    @Override
    public String getCurrentTechnicalActivity() {
        return this.claudeCodeInstance.getCurrentActivity();
    }

    @Override
    public double getTotalCostUSD() {
        return this.claudeCodeInstance.getTotalCostUSD();
    }

    @Override
    public int getTotalTurns() {
        return this.claudeCodeInstance.getTotalTurns();
    }

    @Override
    public void kill() {
        this.claudeCodeInstance.kill();
    }

}
