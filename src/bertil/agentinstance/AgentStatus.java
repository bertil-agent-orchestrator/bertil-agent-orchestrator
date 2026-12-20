package bertil.agentinstance;

// What an agent instance can be doing
public enum AgentStatus {
    // Nothing is running; the next prompt continues the conversation
    IDLE,
    // The agent is answering a prompt
    WORKING,
    // kill() was called, so the instance refuses every prompt for good
    KILLED
}
