package bertil.agentinstance;

// How one prompt ended: the agent's answer, or the reason its run failed (such as a rate limit).
public class AgentResult {

    private final boolean error;

    // The answer, or the reason when the run failed; "" for none, never null
    private final String text;

    // Creates a result; a null text becomes "", so it can be read without a null check.
    public AgentResult(boolean error, String text) {
        this.error = error;
        this.text = text == null ? "" : text;
    }

    // Whether the run failed; the text is then the reason instead of an answer.
    public boolean isError() {
        return this.error;
    }

    // The agent's answer, or the reason the run failed; "" when there is none.
    public String getText() {
        return this.text;
    }

}
