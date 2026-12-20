package bertil.desktop.team;

import bertil.agentinstance.AgentResult;
import bertil.claudewrapper.utils.NumberUtil;
import bertil.desktop.exceptions.BertilBadRequestException;
import bertil.desktop.exceptions.BertilException;
import bertil.desktop.team.exceptions.BertilDuplicateTeamMemberNameException;
import bertil.desktop.team.exceptions.BertilMaxTeamMembersReachedException;
import bertil.desktop.team.exceptions.BertilTeamMemberOnCallUnchangedException;
import bertil.desktop.log.LogService;
import bertil.desktop.utils.DateUtil;
import bertil.desktop.utils.StringUtil;
import bertil.desktop.utils.UUIDUtil;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

// One team: its members and the events between them. Bertil Desktop's own data, and the truth the UI shows.
// It is a Java thread of its own that runs the discussion round robin: each member in turn is sent the events it has not seen and answers.
// One prompt runs at a time per discussion, since each turn waits for the answer before the next member goes.
public class Team extends Thread {

    // What a member answers to stay silent on its turn; an agent rarely answers with nothing at all, so an agreed word is more reliable than an empty answer
    private static final String PASS = "PASS";

    // Who a cron job's prompt is from, as the members see it: "[Cron job]: ..."
    private static final String CRON_JOB_SOURCE = "Cron job";

    // A random UUID, so every team has its own unique ID, such as "3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11"
    private final String id;

    // What the team is called, such as "Pre-game show"; shown in front of every log line
    private final String label;

    // How the members take turns; only stored for now, since run() always goes round robin
    private final TeamType type;

    // The folder every member works in, absolute, such as the repository the team reviews; every member's agent runs there
    private final String workingDirectory;

    // The setting every member shares, such as "Two casters do the pre-game talk before a League of Legends match."; "" for none, never null.
    // Added as the first event, so every member is sent it on its first turn.
    private final String initialTeamPrompt;

    private final LogService logService;

    // The most members the team may have
    private final int maxMembers;

    // The most turns the discussion runs for, a pass included; after the last one the team ends
    private final int maxTurns;

    // Every member, in the order they were added, which is also the order they take turns in; CopyOnWriteArrayList, since members may be added while the loop reads the list
    private final List<TeamMember> members;

    // Everything that happened in the discussion, in order; CopyOnWriteArrayList, since other threads (such as an endpoint) may read it while the loop adds to it
    private final List<TeamEvent> events;

    // The prompts the team gets on a schedule; empty to begin with. CopyOnWriteArrayList, since jobs may be added while the team reads the list
    private final List<TeamCronJob> cronJobs;

    // Set by end(); the loop stops and an ended team takes no more members
    private volatile boolean ended;

    // Set when a member's run fails (such as on a rate limit): nobody gets a turn until the next external event (such as the user's message) clears it.
    // Without it, the failed member would be given its turn again at once and fail over and over
    private volatile boolean paused;

    // What the team is doing right now, for the UI: "Max is thinking..." while a member's prompt runs, "Paused: Max's run failed" after a failure,
    // "Idle" otherwise, and "Ended" once it has ended. Volatile, since the loop writes it and other threads (such as an endpoint) read it
    private volatile String status;

    // What the team says it is working on and how far it has come, such as "Reviewing version 9, 2 of 3 parts done"; "" for none, never null. Reported by a member, usually the leader.
    // Only a label for the user, unlike the status, which the team sets itself. Volatile, since an endpoint writes it and other threads read it
    private volatile String currentTask = "";

    // Who the web pages post the user's messages as; a message from this source answers what the team needs the user for
    private static final String USER_SOURCE = "User";

    // What the team needs the user for, in short, such as "Should I use Postgres or SQLite?"; "" when it doesn't need the user, never null.
    // Set by a member and cleared when the user writes in the discussion. Volatile, since an endpoint writes it and other threads read it
    private volatile String needsUser = "";

    // Creates a new team with a new random ID; start() starts the discussion.
    // label is what it is called, such as "Pre-game show". type is how its members take turns. workingDirectory is the folder every member works in; required, and it must already exist.
    // initialTeamPrompt is the setting every member shares; "" for none, never null;
    // each member still has its own initial system prompt for who it is. maxMembers is the most members it may have;
    // adding one more throws a BertilMaxTeamMembersReachedException. maxTurns is how many turns the discussion runs for before it ends.
    public Team(LogService logService, String label, TeamType type, String workingDirectory, String initialTeamPrompt, int maxMembers, int maxTurns) {
        // Fail fast: without a label, the log can't tell this team from the others
        if (StringUtil.isEmpty(label)) {
            throw new IllegalArgumentException("A team needs a label.");
        }
        // A prompt is never null: "" means none, so every prompt can be read as a string without a null check
        if (initialTeamPrompt == null) {
            throw new IllegalArgumentException("The initial team prompt must not be null; use \"\" for none.");
        }
        // Fail fast: every member's agent would fail to start in a folder that doesn't exist
        if (StringUtil.isEmpty(workingDirectory) || !new File(workingDirectory).isDirectory()) {
            throw new IllegalArgumentException("A team needs an existing folder as its working directory, not \"" + workingDirectory + "\".");
        }
        // Fail fast: a team that can't have a single member is a mistake in the caller
        if (maxMembers < 1) {
            throw new IllegalArgumentException("A team must allow at least one member, not " + maxMembers + ".");
        }
        // Fail fast: a discussion without a single turn is a mistake in the caller
        if (maxTurns < 1) {
            throw new IllegalArgumentException("A team must allow at least one turn, not " + maxTurns + ".");
        }
        this.id = UUIDUtil.generate();
        this.label = label;
        this.type = type;
        // Absolute, so it means the same folder whatever folder the server runs from; normalized, so "." or "..\other-repo" become a clean path
        this.workingDirectory = Path.of(workingDirectory).toAbsolutePath().normalize().toString();
        this.initialTeamPrompt = initialTeamPrompt;
        this.logService = logService;
        this.maxMembers = maxMembers;
        this.maxTurns = maxTurns;
        this.members = new CopyOnWriteArrayList<>();
        this.events = new CopyOnWriteArrayList<>();
        this.cronJobs = new CopyOnWriteArrayList<>();
        this.ended = false;
        this.paused = false;
        this.status = "Idle";

        // Before the first event, so the header is at the top of the team's chat log
        this.logService.appendTeamChatHeader(this.id, this.label, this.workingDirectory, DateUtil.nowUTC());

        // The setting is the first event, so it reaches every member on its first turn
        if (!StringUtil.isEmpty(initialTeamPrompt)) {
            // The source gives the event an author in the web API ("Setting"), the same label the members see it under
            this.addEvent(new TeamEvent(TeamEvent.Type.INITIAL_TEAM_PROMPT, null, "Setting", initialTeamPrompt, true));
        }

        // The Java thread is named after the label, so the discussion is easy to find in thread dumps and the debugger
        this.setName(label);
    }

    // The message with the team's label in front, such as "[Pre-game show] Added member ...", the same way members do.
    private String labeled(String message) {
        return "[" + this.label + "] " + message;
    }

    // The team's unique ID.
    public String getID() {
        return this.id;
    }

    // What the team is called, such as "Pre-game show".
    public String getLabel() {
        return this.label;
    }

    // How the members take turns.
    public TeamType getType() {
        return this.type;
    }

    // The folder every member works in, absolute.
    public String getWorkingDirectory() {
        return this.workingDirectory;
    }

    // The setting every member shares; "" when there is none.
    public String getInitialTeamPrompt() {
        return this.initialTeamPrompt;
    }

    // The most members the team may have.
    public int getMaxMembers() {
        return this.maxMembers;
    }

    // The most turns the discussion runs for.
    public int getMaxTurns() {
        return this.maxTurns;
    }

    // Adds a member; it gets its first turn when its place in the round comes. Can be called before or after start().
    // Throws a BertilMaxTeamMembersReachedException when the team already has its maximum number of members, and a BertilDuplicateTeamMemberNameException when a member has the same name.
    // Synchronized with end() and the loop's waiting, so no member can be added while the team is ending, and a waiting loop wakes up for it.
    public synchronized void addMember(TeamMember member) throws BertilMaxTeamMembersReachedException, BertilDuplicateTeamMemberNameException {

        // Fail fast: an ended team is over, so a new member would be a mistake in the caller
        if (this.ended) {
            throw new IllegalStateException("Team \"" + this.id + "\" has ended, so no member can be added.");
        }

        // Stopped members still count: the cap is on how many the team has had, so the list can't grow past it
        if (this.members.size() >= this.maxMembers) {
            throw new BertilMaxTeamMembersReachedException("Team \"" + this.label + "\" already has its maximum of " + this.maxMembers + " members, so \"" + member.getName() + "\" was not added.");
        }

        // Checked here, under the lock, so two members added at once can't both get the same name; names match ignoring case and spaces around them
        for (TeamMember existing : this.members) {
            if (existing.getName().trim().equalsIgnoreCase(member.getName().trim())) {
                throw new BertilDuplicateTeamMemberNameException("Team \"" + this.label + "\" already has a member called \"" + existing.getName() + "\", so \"" + member.getName() + "\" can't be added; names must be different, ignoring case.");
            }
        }

        // An event, so the others and the UI see who joined; the new member leaves it out of its own prompts, like its own messages.
        // Not to be acted on: otherwise everyone would take a turn just to say hello
        this.addEvent(new TeamEvent(TeamEvent.Type.MEMBER_JOINED, member, null, member.getNameWithTitle() + " joined the team.", false));

        this.logService.info(Team.class, this.labeled("Added member \"" + member.getName() + "\" (" + member.getID() + ")."));

        // Added last, so the loop, which reads the list without the lock, can't give the member a turn before its joined event is in place
        this.members.add(member);

        // A new member may have something to answer (its initial prompt, or what was said before it joined), so a loop waiting for something to do wakes up
        this.notifyAll();
    }

    // Adds an event from outside the discussion, such as a message from the user ("User") or a game feed ("Game feed"); every member gets it on its next turn.
    // Wakes a quiet discussion, so external systems can trigger the members, and resumes a paused one. Ignored, with a warning, once the team has ended.
    // Synchronized with the pause in failTurn, so an event that arrives while a run fails can't be followed by a pause that ignores it.
    public synchronized void addExternalEvent(String source, String text) {

        if (this.ended) {
            this.logService.warning(Team.class, this.labeled("The discussion has ended, so the external event from \"" + source + "\" was ignored."));
            return;
        }

        // The user answered, so the team no longer waits for them; other sources, such as a game feed, answer nothing
        if (USER_SOURCE.equals(source)) {
            this.needsUser = "";
        }

        // Someone from outside spoke, so the members get to try again
        if (this.paused) {
            this.paused = false;
            this.status = "Idle";
            this.logService.info(Team.class, this.labeled("The discussion resumes, since an external event came from \"" + source + "\"."));
        }

        this.addEventAndWake(new TeamEvent(TeamEvent.Type.EXTERNAL_EVENT, null, source, text, true));
        this.logService.info(Team.class, this.labeled("[" + source + "]: " + text));
    }

    // Adds a cron job to the team; TeamPool.triggerCronJobs runs it whenever its pattern matches.
    public void addCronJob(TeamCronJob cronJob) {
        this.cronJobs.add(cronJob);
    }

    // The cron job with the ID, such as "cron-job-3f0c6a8e-..."; null when the team has no such job.
    public TeamCronJob getCronJob(String cronJobID) {
        for (TeamCronJob cronJob : this.cronJobs) {
            if (cronJob.getID().equals(cronJobID)) {
                return cronJob;
            }
        }
        return null;
    }

    // Enables or disables one of the team's cron jobs; a disabled one is skipped until it is enabled again, and the times it missed are not made up for.
    // Adds an event, so the members know and the UI shows it; not to be acted on, so it gives nobody a turn. Throws when the job already has that value, so the caller knows nothing changed.
    public synchronized void setCronJobEnabled(TeamCronJob cronJob, boolean enabled) throws BertilBadRequestException {
        // Fail fast: a job of another team is a mistake in the caller
        if (!this.cronJobs.contains(cronJob)) {
            throw new IllegalArgumentException("Cron job \"" + cronJob.getID() + "\" does not belong to team \"" + this.label + "\".");
        }
        if (cronJob.isEnabled() == enabled) {
            throw new BertilBadRequestException("The cron job \"" + cronJob.getName() + "\" is already " + (enabled ? "enabled" : "disabled") + ".");
        }
        cronJob.setEnabled(enabled);
        String text = "The cron job \"" + cronJob.getName() + "\" is now " + (enabled ? "enabled" : "disabled") + ".";
        this.addEventAndWake(new TeamEvent(TeamEvent.Type.CRON_JOB_ENABLED_UPDATED, null, null, text, false));
        this.logService.info(Team.class, this.labeled(text));
    }

    // Runs a cron job: adds its prompt as an event from "Cron job" and notes when it ran; every member gets it on its next turn, and it wakes a quiet discussion.
    // Unlike an external event it doesn't resume a paused team, so a job that runs every minute can't retry a failing run (such as on a rate limit) over and over.
    public synchronized void addCronJobEvent(TeamCronJob cronJob) {

        if (this.ended) {
            return;
        }

        cronJob.setLastRun(DateUtil.nowUTC());
        this.addEventAndWake(new TeamEvent(TeamEvent.Type.CRON_JOB, null, CRON_JOB_SOURCE, cronJob.getPrompt(), true));
        this.logService.info(Team.class, this.labeled("[" + CRON_JOB_SOURCE + " \"" + cronJob.getName() + "\" " + cronJob.getCronPattern().getPattern() + "]: " + cronJob.getPrompt()));
    }

    // The member with the ID, such as "member-3f0c6a8e-..."; null when the team has no such member.
    public TeamMember getMember(String memberID) {
        for (TeamMember member : this.members) {
            if (member.getID().equals(memberID)) {
                return member;
            }
        }
        return null;
    }

    // Puts one of the team's members on call or takes it off call: a member that is off call is skipped in the round robin (a turn already running finishes).
    // Throws a BertilTeamMemberOnCallUnchangedException when the member already is on call or off call, so the caller knows nothing changed.
    // Adds an event, so the others know who answers and the UI shows it; not to be acted on, like a join, so it gives nobody a turn.
    // Wakes the loop, so a member put on call again gets its turn if it missed something. Synchronized with the loop's waiting, so the wake-up can't be missed.
    public synchronized void setMemberOnCall(TeamMember member, boolean onCall) throws BertilTeamMemberOnCallUnchangedException {
        // Fail fast: a member of another team is a mistake in the caller
        if (!this.members.contains(member)) {
            throw new IllegalArgumentException("\"" + member.getName() + "\" is not a member of team \"" + this.label + "\".");
        }
        if (member.isOnCall() == onCall) {
            throw new BertilTeamMemberOnCallUnchangedException("Member \"" + member.getName() + "\" is already " + (onCall ? "on call" : "off call") + ".");
        }
        member.setOnCall(onCall);
        String text = member.getName() + " is now " + (onCall ? "on call" : "off call") + ".";
        this.addEventAndWake(new TeamEvent(TeamEvent.Type.MEMBER_ON_CALL_UPDATED, null, null, text, false));
        this.logService.info(Team.class, this.labeled(text));
    }

    // Adds the event to the discussion and to the team's chat log; every event goes through here, so the log is complete. Synchronized, so the log has them in the same order.
    private synchronized void addEvent(TeamEvent event) {
        this.events.add(event);
        // A member is shown with its title, an event from outside with its source; an update, such as a member going off call, has neither
        String author = "";
        if (event.getAuthor() != null) {
            author = event.getAuthor().getNameWithTitle();
        } else if (event.getSource() != null) {
            author = event.getSource();
        }
        this.logService.appendTeamChat(this.id, event.getTime(), event.getType().name(), author, event.getText());
    }

    // Adds the event and wakes the loop if it is waiting for something new; synchronized with the loop's waiting, so the wake-up can't be missed.
    private synchronized void addEventAndWake(TeamEvent event) {
        this.addEvent(event);
        this.notifyAll();
    }

    // The discussion: members take turns in the order they were added, until maxTurns turns have been taken or end() is called; then the team ends.
    @Override
    public void run() {

        this.logService.info(Team.class, this.labeled("Team \"" + this.id + "\" started."));

        int turns = 0;
        int nextMember = 0;

        while (!this.ended && turns < this.maxTurns) {

            // Sleeps until someone has something new to answer, rather than checking over and over, which would keep a CPU core busy
            if (!this.waitForSomethingNew()) {
                break;
            }

            // Whose turn it is; the modulo wraps around to the first member after the last
            TeamMember member = this.members.get(nextMember % this.members.size());
            nextMember++;

            // A member with nothing new to answer is skipped, without using up a turn
            if (!this.hasSomethingNew(member)) {
                continue;
            }

            turns++;
            this.takeTurn(member, turns);

        }

        // Every way out of the loop ends the team, so the members are stopped and nothing is left running
        this.end();

    }

    // Waits until at least one member has something new to answer; returns false when the team was ended while waiting.
    private synchronized boolean waitForSomethingNew() {
        while (!this.ended && (this.paused || !this.anyoneHasSomethingNew())) {
            if (this.paused) {
                this.logService.info(Team.class, this.labeled("The discussion is paused after a failed run, so it waits for an external event."));
            } else {
                this.logService.info(Team.class, this.labeled("Nobody has anything new to answer, so the discussion waits for a new event."));
            }
            try {
                this.wait();
            } catch (InterruptedException exception) {
                // Only end() is expected to wake the team this way; the loop condition decides what happens next
            }
        }
        return !this.ended;
    }

    // Whether any member has something new to answer.
    private boolean anyoneHasSomethingNew() {
        for (TeamMember member : this.members) {
            if (this.hasSomethingNew(member)) {
                return true;
            }
        }
        return false;
    }

    // Whether the member has something to answer: its first turn when it has an initial prompt (so the prompt is delivered),
    // or an event by someone else it has not been sent. A member without an initial prompt waits until there is something to answer, such as the user's first message.
    // Only events that should be acted on count; the others (such as a join or a failed run) are passed on with the next prompt, but wake nobody.
    // A member that is off call never has anything new, so the round robin skips it.
    private boolean hasSomethingNew(TeamMember member) {
        if (!member.isOnCall()) {
            return false;
        }
        if (!member.hasHadTurn() && !StringUtil.isEmpty(member.getInitialPrompt())) {
            return true;
        }
        for (TeamEvent event : this.newEventsFor(member)) {
            if (event.shouldBeActedOn()) {
                return true;
            }
        }
        return false;
    }

    // The events the member has not been sent yet, leaving out its own messages, which it already knows.
    private List<TeamEvent> newEventsFor(TeamMember member) {
        List<TeamEvent> newEvents = new ArrayList<>();
        for (int i = member.getReadEvents(); i < this.events.size(); i++) {
            TeamEvent event = this.events.get(i);
            if (event.getAuthor() != member) {
                newEvents.add(event);
            }
        }
        return newEvents;
    }

    // Gives the member one turn: sends it what is new, waits for the answer and adds the answer as an event, unless it passed.
    private void takeTurn(TeamMember member, int turn) {

        // Counted before sending, so the events added while the prompt runs count as new on the member's next turn
        int eventCount = this.events.size();
        String prompt = this.buildPrompt(member);

        this.logService.info(Team.class, this.labeled("Turn " + turn + " of " + this.maxTurns + ": \"" + member.getName() + "\"."));

        // Shows who the discussion is waiting for, for as long as the prompt runs
        this.status = member.getName() + " is thinking...";

        AgentResult result;
        try {
            result = member.prompt(prompt);
            // Done thinking; checked so a late answer can't overwrite the "Ended" that end() set
            if (!this.ended) {
                this.status = "Idle";
            }
        } catch (BertilException exception) {
            // A prompt killed by end() throws too, but that is expected, not a failure
            if (this.ended) {
                return;
            }
            this.logService.error(Team.class, this.labeled("\"" + member.getName() + "\" could not take the turn: " + exception.getMessage() + " " + exception.getMetadata()));
            this.failTurn(member, exception.getMessage(), eventCount);
            return;
        }

        // A failed run (such as a rate limit or hitting its own limits) gives its reason as the text
        if (result.isError()) {
            this.failTurn(member, result.getText(), eventCount);
            return;
        }

        // Marked as read only now that the run succeeded, so a failed run's events are sent again on the next turn instead of being lost
        member.setReadEvents(eventCount);

        String text = result.getText().trim();

        // An empty answer or the agreed word means the member stays silent this turn; "PASS." counts too, since an agent may end the word with a period
        if (text.isEmpty() || text.equals(PASS) || text.equals(PASS + ".")) {
            this.logService.info(Team.class, this.labeled("\"" + member.getName() + "\" passed."));
            return;
        }

        this.addEventAndWake(new TeamEvent(TeamEvent.Type.MEMBER_MESSAGE, member, null, text, true));
        this.logService.info(Team.class, this.labeled("[" + member.getName() + "]: " + text));
    }

    // After a failed run: posts the reason (when there is one) so the user and the other members see it, and pauses the team until the next external event.
    // The member's events stay unread, so it is sent them again on its next turn. The error is not to be acted on, so failing members can't wake each other in a loop.
    // eventCount is how many events there were when the turn started; an external event after that means someone already answered the failure, so the team doesn't pause.
    // Synchronized with addExternalEvent, so an external event can't slip in between the check and the pause.
    private synchronized void failTurn(TeamMember member, String reason, int eventCount) {

        if (this.ended) {
            return;
        }

        if (!StringUtil.isEmpty(reason)) {
            this.addEvent(new TeamEvent(TeamEvent.Type.MEMBER_ERROR, member, null, reason.trim(), false));
        }

        for (int i = eventCount; i < this.events.size(); i++) {
            if (this.events.get(i).getType() == TeamEvent.Type.EXTERNAL_EVENT) {
                this.status = "Idle";
                this.logService.warning(Team.class, this.labeled("\"" + member.getName() + "\"'s run failed: " + reason + " An external event came during the run, so the discussion goes on."));
                return;
            }
        }

        this.paused = true;
        this.status = "Paused: " + member.getName() + "'s run failed";
        this.logService.warning(Team.class, this.labeled("\"" + member.getName() + "\"'s run failed: " + reason + " The discussion is paused until the next external event."));
    }

    // The prompt for the member's turn: its initial prompt on the first turn, then the new events as plain text lines, then whose turn it is and what the user sees as its current task.
    // Plain text rather than JSON, since it reads like a conversation to the agent and uses fewer tokens.
    private String buildPrompt(TeamMember member) {

        StringBuilder prompt = new StringBuilder();

        if (!member.hasHadTurn() && !StringUtil.isEmpty(member.getInitialPrompt())) {
            prompt.append(member.getInitialPrompt()).append("\n\n");
        }

        List<TeamEvent> newEvents = this.newEventsFor(member);
        if (!newEvents.isEmpty()) {
            prompt.append("New in the discussion:\n");
            for (TeamEvent event : newEvents) {
                if (event.getType() == TeamEvent.Type.INITIAL_TEAM_PROMPT) {
                    prompt.append("[Setting]: ").append(event.getText()).append("\n");
                } else if (event.getType() == TeamEvent.Type.EXTERNAL_EVENT || event.getType() == TeamEvent.Type.CRON_JOB) {
                    prompt.append("[").append(event.getSource()).append("]: ").append(event.getText()).append("\n");
                } else if (event.getType() == TeamEvent.Type.MEMBER_JOINED) {
                    prompt.append("[").append(event.getAuthor().getNameWithTitle()).append(" joined the team]\n");
                } else if (event.getType() == TeamEvent.Type.MEMBER_ON_CALL_UPDATED || event.getType() == TeamEvent.Type.CRON_JOB_ENABLED_UPDATED) {
                    prompt.append("[").append(event.getText()).append("]\n");
                } else if (event.getType() == TeamEvent.Type.MEMBER_ERROR) {
                    prompt.append("[").append(event.getAuthor().getName()).append("'s run failed]: ").append(event.getText()).append("\n");
                } else {
                    prompt.append("[").append(event.getAuthor().getName()).append("]: ").append(event.getText()).append("\n");
                }
            }
            prompt.append("\n");
        }

        // The agent's run ends once the member has replied, and its own message gives it no new turn, so a member that only promises to do something would never do it
        prompt.append("It is your turn. If something needs doing, do it now with your tools, before you reply: your turn ends when you reply, and you only get another one when someone else writes something.");
        prompt.append(" Never say you will do something later; do it, then say what you did.");
        // The member is reminded of what it reported, since it otherwise forgets, and the user would see an old task for as long as nothing changes it.
        // The check before replying is also there without a task, since one reported during this turn may be done when the turn ends, and there may be no later turn to correct it in
        // Only the endpoint's name, since the member's system prompt has the whole curl call
        String currentTask = member.getCurrentTask();
        prompt.append("\n\nYour current task, as the user sees it: ").append(currentTask.isEmpty() ? "none" : currentTask);
        prompt.append("\nTo change it, use update-team-member-current-task (see your system prompt). Keep it true, and clear it with \"\" before you reply if you are done.");
        prompt.append("\n\nReply with only what you say, or exactly ").append(PASS).append(" if you have nothing to add.");

        return prompt.toString();
    }

    // Ends the team and every member in it, at once: the member speaking has its running prompt killed, and the loop stops.
    // The members and events stay, so the team still shows who took part and what was said. Calling it again does nothing.
    public synchronized void end() {

        if (this.ended) {
            return;
        }

        this.ended = true;
        this.status = "Ended";
        // Nobody is left to read an answer
        this.needsUser = "";

        for (TeamMember member : this.members) {
            member.stop();
        }

        // Wakes the loop if it is waiting for something new
        this.notifyAll();

        this.logService.info(Team.class, this.labeled("Team \"" + this.id + "\" ended with " + this.members.size() + " members, " + this.events.size() + " events, " + this.getTotalTurns() + " agent turns and $" + NumberUtil.toPlainString(this.getTotalCost(), 8) + "."));
    }

    // What the team is doing right now: "Max is thinking...", "Paused: Max's run failed", "Idle" or "Ended".
    public String getStatus() {
        return this.status;
    }

    // What the team says it is working on and how far it has come; "" when nothing has been reported.
    public String getCurrentTask() {
        return this.currentTask;
    }

    // Sets what the team says it is working on; "" clears it, never null. Adds no event and gives nobody a turn, like a member's current task.
    public void setCurrentTask(String currentTask) {
        this.currentTask = currentTask;
    }

    // What the team needs the user for, in short; "" when it doesn't need the user.
    public String getNeedsUser() {
        return this.needsUser;
    }

    // Sets what the team needs the user for; "" clears it, never null. Returns whether it is a new question, so the caller can tell the user once and not again when a member repeats it.
    // Adds no event and doesn't pause the team: the member asks in the discussion too, and the others can go on with what doesn't depend on the answer.
    // Synchronized with end() and addExternalEvent(), so it can't be set on an ended team. The newest question replaces an older one.
    public synchronized boolean setNeedsUser(String needsUser) throws BertilBadRequestException {
        if (this.ended) {
            throw new BertilBadRequestException("Team \"" + this.label + "\" has ended, so it was not updated.");
        }
        boolean isNew = !needsUser.isEmpty() && !needsUser.equals(this.needsUser);
        this.needsUser = needsUser;
        if (isNew) {
            this.logService.info(Team.class, this.labeled("Needs the user: " + needsUser));
        }
        return isNew;
    }

    // Whether end() has been called.
    public boolean isEnded() {
        return this.ended;
    }

    // The cost of the whole discussion so far, in USD: every member's prompts added up.
    public double getTotalCost() {
        double total = 0;
        for (TeamMember member : this.members) {
            total += member.getTotalCostUSD();
        }
        return total;
    }

    // The number of agent turns of the whole discussion so far: every member's turns added up.
    // Not the same as the discussion's own turns (maxTurns): one discussion turn is one prompt, which can take several agent turns when the agent uses tools.
    public int getTotalTurns() {
        int total = 0;
        for (TeamMember member : this.members) {
            total += member.getTotalTurns();
        }
        return total;
    }

    // Every member, in the order they were added; a copy, so callers can't change the team's own list.
    public List<TeamMember> getMembers() {
        return List.copyOf(this.members);
    }

    // Every event, in order; a copy, so callers can't change the team's own list.
    public List<TeamEvent> getEvents() {
        return List.copyOf(this.events);
    }

    // Every cron job, in the order they were added; a copy, so callers can't change the team's own list.
    public List<TeamCronJob> getCronJobs() {
        return List.copyOf(this.cronJobs);
    }

}
