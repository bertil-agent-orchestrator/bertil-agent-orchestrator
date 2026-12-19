package bertil.desktop.team;

import bertil.claudewrapper.claude.ClaudeCodeInstance;
import bertil.claudewrapper.claude.ClaudeCodeResult;
import bertil.claudewrapper.process.ProcessService;
import bertil.desktop.exceptions.BertilException;
import bertil.desktop.log.LogService;
import bertil.desktop.utils.UUIDUtil;

// One Bertil taking part in a team: a name, one Claude conversation, and how far it has read in the team.
// Not a Java thread: the team's own Java thread calls prompt() on each member in turn.
public class TeamMember {

    // Every member ID starts with this, so it can't be mistaken for another kind of ID
    private static final String ID_PREFIX = "member-";

    // "member-" and a random UUID, such as "member-3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11"
    private final String id;

    // What the member is called, such as "Max"; shown in front of every log line and in front of its messages to the others
    private final String name;

    // What the member does in the team, such as "Back-end developer"; "" for none, never null. Shown in the members table, not sent to claude
    private final String title;

    // The one Claude conversation of this member; every prompt continues the same session
    private final ClaudeCodeInstance claudeCodeInstance;

    // The model and effort every prompt runs with, such as "opus" and "high"
    private final String modelName;
    private final String modelEffort;

    // A private brief sent only on the member's first turn, such as "Open the show."; "" for none, never null
    private final String initialPrompt;

    // How many of the team's events the member has been sent; the events from here on are new to it.
    // Only read and changed by the team's Java thread.
    private int readEvents;

    // Whether the member has had a turn yet; its first turn is sent even when there are no new events, so its initial prompt is delivered
    private boolean hasHadTurn;

    // Whether the member is on call, so it gets turns in the round robin; one that is off call is skipped, and what happens meanwhile stays unread, so it gets it all once it is put on call again.
    // True by default. Volatile, since it is changed from outside (such as an endpoint) while the team reads it
    private volatile boolean onCall = true;

    // What the member should be working on right now, such as "Review WebServerService for security issues"; "" for none, never null. Sent with every prompt while it is set.
    // Volatile, since it is changed from outside (such as an endpoint) while the team reads it
    private volatile String currentTask = "";

    // What the member should be working on right now; "" when it has no task.
    public String getCurrentTask() {
        return this.currentTask;
    }

    // Package-private: changed through Team.setMemberCurrentTask, which also adds the event that tells the team. "" clears it, never null.
    void setCurrentTask(String currentTask) {
        this.currentTask = currentTask;
    }

    // Whether the member is on call, so it gets turns in the round robin.
    public boolean isOnCall() {
        return this.onCall;
    }

    // Package-private: changed through Team.setMemberOnCall, which also wakes the team so a member put on call again gets its turn.
    void setOnCall(boolean onCall) {
        this.onCall = onCall;
    }

    // Takes everything the Claude instance needs and the initial prompt; nothing runs until the team gives the member a turn.
    // name is what the member is called, such as "Max"; it is also given to the Claude instance as its label, so both log with the same "[Max]".
    // initialPrompt is its private brief for its first turn; "" for none, never null.
    // workingDirectory is the folder the member's claude works in, such as a repository to review or a shared workspace; required, and it must already exist.
    // initialSystemPrompt is who the member is (such as "You are Max, a hype play-by-play caster."), sent with every prompt; null or blank for none.
    public TeamMember(
            LogService logService,
            ProcessService processService,
            String name,
            String title,
            String workingDirectory,
            String modelName,
            String modelEffort,
            int maxTurns,
            double maxBudgetUSD,
            String settingsFilePath,
            String initialSystemPrompt,
            String initialPrompt
    ) {
        // A prompt is never null: "" means none, so every prompt can be read as a string without a null check
        if (initialPrompt == null) {
            throw new IllegalArgumentException("The initial prompt must not be null; use \"\" for none.");
        }
        // A title is never null either: "" means none
        if (title == null) {
            throw new IllegalArgumentException("The title must not be null; use \"\" for none.");
        }
        this.id = ID_PREFIX + UUIDUtil.generate();
        this.name = name;
        this.title = title;
        this.modelName = modelName;
        this.modelEffort = modelEffort;
        this.initialPrompt = initialPrompt;
        this.readEvents = 0;
        this.hasHadTurn = false;

        this.claudeCodeInstance = new ClaudeCodeInstance(
                logService,
                processService,
                name,
                workingDirectory,
                modelName,
                modelEffort,
                maxTurns,
                maxBudgetUSD,
                settingsFilePath,
                initialSystemPrompt
        );
    }

    // The member's unique ID, such as "member-3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11".
    public String getID() {
        return this.id;
    }

    // What the member is called, such as "Max".
    public String getName() {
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

    // The model the member's claude runs, such as "opus".
    public String getModelName() {
        return this.modelName;
    }

    // The effort the model runs with, such as "high".
    public String getModelEffort() {
        return this.modelEffort;
    }

    // The folder the member's claude works in, absolute.
    public String getWorkingDirectory() {
        return this.claudeCodeInstance.getWorkingDirectory();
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

    // Sends one prompt and blocks until claude has answered; throws when claude could not be run or the member has been stopped.
    // Only a successful run counts as the first turn, so after a failed one the initial prompt is sent again.
    public ClaudeCodeResult prompt(String prompt) throws BertilException {
        ClaudeCodeResult result;
        try {
            result = this.claudeCodeInstance.prompt(prompt);
        } catch (bertil.claudewrapper.exceptions.BertilException exception) {
            // The wrapper's exception is turned into ours with its metadata kept, such as the output of a failed run
            BertilException bertilException = new BertilException(exception);
            exception.getMetadata().forEach(bertilException::addMetadata);
            throw bertilException;
        }
        if (!result.isError()) {
            this.hasHadTurn = true;
        }
        return result;
    }

    // Whether the member's claude is idle, working on a prompt or killed for good. Returns at once, also while a prompt runs.
    public ClaudeCodeInstance.Status getStatus() {
        return this.claudeCodeInstance.getStatus();
    }

    // What the member is doing right now, such as "Editing team.js"; "" unless it is working. Returns at once, also while a prompt runs.
    public String getCurrentActivity() {
        return this.claudeCodeInstance.getCurrentActivity();
    }

    // The cost of every prompt the member has run so far, in USD.
    public double getTotalCostUSD() {
        return this.claudeCodeInstance.getTotalCostUSD();
    }

    // The number of Claude turns of every prompt the member has run so far.
    public int getTotalTurns() {
        return this.claudeCodeInstance.getTotalTurns();
    }

    // Stops the member for good: kills a running prompt and refuses later ones. Returns at once.
    public void stop() {
        this.claudeCodeInstance.kill();
    }

}
