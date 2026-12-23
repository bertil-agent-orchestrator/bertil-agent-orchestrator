package bertil.agentinstance;

// One conversation with one AI agent, whichever agent it is: every prompt continues the same conversation.
// Bertil Agent Orchestrator only uses agents through this interface, so supporting another agent means writing another implementation, such as claude.ClaudeAgentInstance.
// Every method but prompt() must return at once, also while a prompt runs in another thread.
public interface AgentInstance {

    // Sends one prompt in the conversation and blocks until the agent has answered.
    // A failed run (such as a rate limit) is returned with isError() true; throws when the agent could not be run, or was killed before or during the prompt.
    AgentResult prompt(String prompt) throws AgentException;

    // What the instance is called in the log, such as "Max".
    String getLabel();

    // The folder the agent works in, absolute.
    String getWorkingDirectory();

    // The model the agent runs, such as "opus".
    String getModelName();

    // The effort the model runs with, such as "high"; "" for an agent that has no such setting.
    String getModelEffort();

    // The ID the agent's own program knows the conversation by, so it can be found or resumed there; "" before the first prompt has been answered, or for an agent that has none.
    // It can change from one prompt to the next, when the agent goes on in a new session. Never waits for a running prompt.
    String getSessionID();

    // The next prompt the agent predicts the user will write, from the last answered prompt; "" for none, or for an agent that gives none, never null. Never waits for a running prompt.
    String getPromptSuggestion();

    // Whether the agent is idle, working on a prompt or killed for good.
    AgentStatus getStatus();

    // The low-level step the agent is on right now, worked out from its tool calls, such as "Editing team.js" or "Thinking"; "" unless the status is WORKING.
    String getCurrentTechnicalActivity();

    // The cost of every prompt so far, in USD, as the agent estimates it; 0 when it reports none.
    double getTotalCostUSD();

    // The number of the agent's own turns in every prompt so far; one prompt can take several, such as one per tool call.
    int getTotalTurns();

    // Kills the instance for good: ends the running prompt, if any, whose prompt() then throws, and refuses every later one.
    void kill();

}
