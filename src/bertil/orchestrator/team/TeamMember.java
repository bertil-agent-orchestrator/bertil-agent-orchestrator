package bertil.orchestrator.team;

import bertil.agentinstance.AgentException;
import bertil.agentinstance.AgentInstance;
import bertil.agentinstance.AgentResult;
import bertil.agentinstance.AgentStatus;
import bertil.orchestrator.atomic.AtomicString;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.utils.UUIDUtil;

import java.time.LocalDateTime;

// One Bertil taking part in a team: a name, one conversation with an agent, its own thread, and how far it has read in the team.
// The member owns its thread: the team starts it with startThread() when the member joins, running Team.runMember, which gives the member its turns; kill() ends both the agent and the thread.
// It holds a Thread rather than being one, since Thread's final getName() returns a String and would clash with the member's own, and a Thread would expose start(), run() and the rest to every caller.
public class TeamMember {

    // Every member ID starts with this, so it can't be mistaken for another kind of ID
    private static final String ID_PREFIX = "member-";

    // "member-" and a random UUID, such as "member-3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11"
    private final String id;

    // What the member is called, such as "Max" (a TeamMemberName, so its length is checked by its own type); shown in front of every log line and in front of its messages to the others
    private final TeamMemberName name;

    // What the member does in the team, such as "Back-end developer"; "" for none, never null. Shown in the members table, not sent to the agent
    private final String title;

    // The one agent conversation of this member, whichever agent it is; every prompt continues the same conversation
    private final AgentInstance agentInstance;

    // The member's own thread, which runs its turns; null until the team starts it. Volatile, since kill() can run on another thread than the one that started it
    private volatile Thread thread;

    // A private brief sent only on the member's first turn, such as "Open the show."; "" for none, never null
    private final String initialPrompt;

    // Whether the team page reads the member's messages aloud; chosen when it was added, and nothing to the agent
    private final boolean ttsEnabled;

    // How many of the team's events the member has been sent; the events from here on are new to it.
    // Only read and changed by the member's own thread.
    private int readEvents;

    // Only read and changed by the member's own thread. Whether the member has had a turn yet; its first turn is sent even when there are no new events, so its initial prompt is delivered
    private boolean hasHadTurn;

    // Whether the member is on call, so it gets turns; one that is off call gets none, and what happens meanwhile stays unread, so it gets it all once it is put on call again.
    // True by default. Volatile, since it is changed from outside (such as an endpoint) while the team reads it
    private volatile boolean onCall = true;

    // What the member says it is working on, such as "Reviewing WebServerService for security issues"; "" for none, never null. Reported by the member itself, if it wants to.
    // Only a label for the user, never an instruction: work is given out in the discussion. Each turn's prompt reminds the member of it, so it can correct or clear an old one.
    // Volatile, since it is changed from outside (such as an endpoint) while the team reads it
    private volatile String currentTask = "";

    // How many times the rest can grow fourfold: the longest is 4 to the power of this in seconds, so 4 is 256 seconds, a bit over four minutes
    private static final int MAX_REST_QUADRUPLINGS = 4;

    // Why the member isn't working when its agent is idle: IDLE (nothing to answer), WAITING or RESTING.
    // Volatile, since the member's thread sets it while other threads (such as an endpoint) read it
    private volatile TeamMemberStatus statusBetweenTurns = TeamMemberStatus.IDLE;

    // How many turns in a row the member has passed on. Only read and changed by the member's own thread
    private int passesInARow = 0;

    // The cooldown after passing: how many seconds the member still rests, counted down by one every tick; 0 when it doesn't rest.
    // Volatile, since the member's thread changes it while other threads (such as an endpoint) read it
    private volatile int restingSecondsLeft = 0;

    // Notes that the member passed, so it rests: 4 seconds after the first pass, then 16, 64 and at most 256 for every pass in a row.
    void restAfterPass() {
        this.passesInARow++;
        // 1 << 2n is 4 to the power of n
        this.restingSecondsLeft = 1 << (2 * Math.min(this.passesInARow, MAX_REST_QUADRUPLINGS));
    }

    // Notes that the member said something, so it doesn't rest and its next pass counts as the first again.
    void clearRest() {
        this.passesInARow = 0;
        this.restingSecondsLeft = 0;
    }

    // Counts the rest down by one second; called by the member's own thread every tick, which is one second.
    void countDownRest() {
        // Read and then written in two steps, which is safe since only the member's own thread ever changes it; other threads only read it
        int secondsLeft = this.restingSecondsLeft;
        if (secondsLeft > 0) {
            this.restingSecondsLeft = secondsLeft - 1;
        }
    }

    // How many seconds the member still rests after passing; 0 when it doesn't rest. Can be above 0 while the status is IDLE, when there is nothing new for it anyway.
    public int getRestingSecondsLeft() {
        return this.restingSecondsLeft;
    }

    // Whether the member still rests after passing.
    boolean isResting() {
        return this.restingSecondsLeft > 0;
    }

    // How many turns in a row the member has passed on.
    int getPassesInARow() {
        return this.passesInARow;
    }

    // When the member's last turn ended, in UTC like every other date in the project, whether it answered, passed or failed; null until its first turn has ended.
    // Volatile, since the member's thread sets it while other threads (such as an endpoint) read it
    private volatile LocalDateTime lastTurnEnded = null;

    // When the member's last turn ended, in UTC; null when it has not finished a turn yet.
    public LocalDateTime getLastTurnEnded() {
        return this.lastTurnEnded;
    }

    // Notes when the member's last turn ended; only the team does this, when the turn is over.
    void setLastTurnEnded(LocalDateTime lastTurnEnded) {
        this.lastTurnEnded = lastTurnEnded;
    }

    // What the member is working on; "" when nothing has been reported.
    public String getCurrentTask() {
        return this.currentTask;
    }

    // Sets what the member says it is working on; "" clears it, never null. Only called by Team.setMemberCurrentTask, which adds the event.
    void setCurrentTask(String currentTask) {
        this.currentTask = currentTask;
    }

    // Whether the member is on call, so it gets turns.
    public boolean isOnCall() {
        return this.onCall;
    }

    // Package-private: changed through Team.setMemberOnCall, which also adds an event that says so.
    void setOnCall(boolean onCall) {
        this.onCall = onCall;
    }

    // A new unique ID for a member, such as "member-3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11"; made before the member, since its agent is told the ID in its system prompt.
    public static String generateID() {
        return ID_PREFIX + UUIDUtil.generate();
    }

    // Takes the agent the member is and its initial prompt; nothing runs until the team gives the member a turn.
    // id is its unique ID, from generateID(). name is a TeamMemberName, such as "Max"; toString() gives the plain text, which the agent instance should have as its label, so both log with the same "[Max]".
    // title is what it does in the team; "" for none, never null. ttsEnabled says whether its messages are read aloud. initialPrompt is its private brief for its first turn; "" for none, never null.
    public TeamMember(String id, TeamMemberName name, String title, AgentInstance agentInstance, boolean ttsEnabled, String initialPrompt) {
        // A prompt is never null: "" means none, so every prompt can be read as a string without a null check
        if (initialPrompt == null) {
            throw new IllegalArgumentException("The initial prompt must not be null; use \"\" for none.");
        }
        // A title is never null either: "" means none
        if (title == null) {
            throw new IllegalArgumentException("The title must not be null; use \"\" for none.");
        }
        this.id = id;
        this.name = name;
        this.title = title;
        this.agentInstance = agentInstance;
        this.ttsEnabled = ttsEnabled;
        this.initialPrompt = initialPrompt;
        this.readEvents = 0;
        this.hasHadTurn = false;
    }

    // The member's unique ID, such as "member-3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11".
    public String getID() {
        return this.id;
    }

    // What the member is called, such as "Max", as a TeamMemberName; call toString() where a plain String is needed.
    public TeamMemberName getName() {
        return this.name;
    }

    // The name followed by the title in parentheses, such as "Max (Lead developer)", since a member always has a title; used where people read who someone is.
    public String getNameWithTitle() {
        return this.name + " (" + this.title + ")";
    }

    // What the member does in the team, such as "Back-end developer"; "" when there is none.
    public String getTitle() {
        return this.title;
    }

    // Whether the team page reads the member's messages aloud.
    public boolean isTTSEnabled() {
        return this.ttsEnabled;
    }

    // The model the member's agent runs, such as "opus".
    public String getModelName() {
        return this.agentInstance.getModelName();
    }

    // The effort the model runs with, such as "high".
    public String getModelEffort() {
        return this.agentInstance.getModelEffort();
    }

    // The ID the member's agent knows its conversation by, such as Claude Code's session ID; "" before its first answer.
    public String getAgentInstanceSessionID() {
        return this.agentInstance.getSessionID();
    }

    // The next prompt the member's agent predicts the user will write, from its last answered prompt; "" for none.
    public String getPromptSuggestion() {
        return this.agentInstance.getPromptSuggestion();
    }

    // The folder the member's agent works in, absolute.
    public String getWorkingDirectory() {
        return this.agentInstance.getWorkingDirectory();
    }

    // The private brief for its first turn; "" when there is none.
    public String getInitialPrompt() {
        return this.initialPrompt;
    }

    // How many of the team's events the member has been sent.
    public int getReadEvents() {
        return this.readEvents;
    }

    // Marks the team's first readEvents events as sent to the member.
    public void setReadEvents(int readEvents) {
        this.readEvents = readEvents;
    }

    // Whether the member has had a turn yet.
    public boolean hasHadTurn() {
        return this.hasHadTurn;
    }

    // Sends one prompt and blocks until the agent has answered; throws when the agent could not be run or the member has been stopped.
    // Only a successful run counts as the first turn, so after a failed one the initial prompt is sent again.
    public AgentResult prompt(String prompt) throws BertilException {
        AgentResult result;
        try {
            result = this.agentInstance.prompt(prompt);
        } catch (AgentException exception) {
            // The agent's exception is turned into ours with its metadata kept, such as the output of a failed run
            BertilException bertilException = new BertilException(exception);
            exception.getMetadata().forEach(bertilException::addMetadata);
            throw bertilException;
        }
        if (!result.isError()) {
            this.hasHadTurn = true;
        }
        return result;
    }

    // Whether the member is idle, waiting for a free place, resting after passing, working on a prompt or killed for good. Returns at once, also while a prompt runs.
    // What the agent is doing comes first, since the team only knows why a member that isn't running doesn't start.
    public TeamMemberStatus getStatus() {
        AgentStatus agentStatus = this.agentInstance.getStatus();
        if (agentStatus == AgentStatus.KILLED) {
            return TeamMemberStatus.KILLED;
        }
        if (agentStatus == AgentStatus.WORKING) {
            return TeamMemberStatus.WORKING;
        }
        return this.statusBetweenTurns;
    }

    // Sets why the member isn't working: IDLE, WAITING or RESTING; only the team does this, every time the member checks for something new.
    void setStatusBetweenTurns(TeamMemberStatus statusBetweenTurns) {
        this.statusBetweenTurns = statusBetweenTurns;
    }

    // The low-level step the member is on right now, such as "Editing team.js"; "" unless it is working. What it is working on as a whole is its current task. Returns at once, also while a prompt runs.
    public String getCurrentTechnicalActivity() {
        return this.agentInstance.getCurrentTechnicalActivity();
    }

    // The cost of every prompt the member has run so far, in USD.
    public double getTotalCostUSD() {
        return this.agentInstance.getTotalCostUSD();
    }

    // The number of agent turns of every prompt the member has run so far.
    public int getTotalTurns() {
        return this.agentInstance.getTotalTurns();
    }

    // Starts the member's own thread, which runs what the team gives it (Team.runMember) under the given name, such as "Trip planning / Sarah". Only the team calls it, once, when the member joins.
    void startThread(Runnable runnable, String threadName) {
        if (this.thread != null) {
            throw new IllegalStateException("The thread of \"" + this.name + "\" has already been started.");
        }
        this.thread = new Thread(runnable, threadName);
        this.thread.start();
    }

    // Kills the member for good: kills its agent, which ends a running prompt and refuses later ones, and interrupts its thread, so the thread stops at once instead of on its next tick.
    // Returns at once without waiting for the thread, since the caller may hold the team's lock, which the thread needs to finish its turn.
    public void kill() {
        this.agentInstance.kill();
        Thread thread = this.thread;
        if (thread != null) {
            thread.interrupt();
        }
    }

    // The name of a member, such as "Max"; validate() checks its length. Its own type so the rules of a name are kept in one place.
    public static class TeamMemberName extends AtomicString {

        // Takes the name of the member, as the request sent it.
        public TeamMemberName(String value) {
            super(value);
        }

        // The fewest characters the name may have.
        @Override
        public int getMinLength() {
            // The fewest characters a member's name may have: 3, since a name is the label on every log line and a name of one or two characters is rare, so it is refused; "Al" is the cost of that.
            return 3;
        }

        // The most characters the name may have.
        @Override
        public int getMaxLength() {
            // The most characters a member's name may have, so a name can't fill a log line or every prompt that mentions it.
            return 100;
        }

    }

}
