package bertil.orchestrator.team;

import bertil.orchestrator.atomic.AtomicDirectoryString;
import bertil.orchestrator.atomic.AtomicString;
import bertil.agentinstance.AgentResult;
import bertil.claudewrapper.utils.NumberUtil;
import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.team.exceptions.BertilDuplicateTeamMemberNameException;
import bertil.orchestrator.team.exceptions.BertilMaxTeamMembersReachedException;
import bertil.orchestrator.team.exceptions.BertilTeamMemberOnCallUnchangedException;
import bertil.orchestrator.log.LogService;
import bertil.orchestrator.utils.DateUtil;
import bertil.orchestrator.utils.PromptGenerationUtil;
import bertil.orchestrator.utils.StringUtil;

import java.io.File;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

// One team: its members and the events between them. Bertil Agent Orchestrator's own data, and the truth the UI shows.
// Every member has a Java thread of its own, which checks once per tick whether the discussion has something new for that member, and if so sends it the events it has not seen and adds its answer as an event, which the others find on their next tick.
// So the members work at the same time, each at its own pace; one member still takes one turn at a time.
public class Team {

    // What a member answers to stay silent on its turn; an agent rarely answers with nothing at all, so an agreed word is more reliable than an empty answer
    private static final String PASS = "PASS";

    // The most named directories a team may have, so every member's system prompt and command line stay a sensible size
    private static final int MAX_NAMED_DIRECTORIES = 24;

    // Who a cron job's prompt is from, as the members see it: "[Cron job]: ..."
    private static final TeamEvent.EventSource CRON_JOB_SOURCE = new TeamEvent.EventSource("Cron job");

    // A random UUID, so every team has its own unique ID, such as "3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11"
    private final String id;

    // What the team is called, such as "Pre-game show" (a TeamName, so its length is checked by its own type); shown in front of every log line. Volatile, since update-team-name can change it while other threads read it
    private volatile TeamName name;

    // The folder every member works in, absolute, such as the repository the team reviews; every member's agent runs there
    private final String workingDirectory;

    // The other directories every member may work in, each with a name the prompts use; empty until some are added (before the first member), never null
    private final List<TeamNamedDirectory> namedDirectories;

    // The setting every member shares, such as "Two casters do the pre-game talk before a League of Legends match."; "" for none, never null.
    // Added as the first event, so every member is sent it on its first turn.
    private final String initialTeamPrompt;

    private final LogService logService;

    // The most members the team may have
    private final int maxMembers;

    // The most turns the discussion runs for, a pass included; after the last one the team ends
    private final int maxTurns;

    // How many members may work at the same time; a member with something to answer doesn't start while that many are running (see startTurn)
    private final int maxConcurrentWorkers;

    // Every member, in the order they were added; CopyOnWriteArrayList, since members may be added while other threads read the list
    private final List<TeamMember> members;

    // Everything that happened in the discussion, in order; CopyOnWriteArrayList, since every member's thread adds to it while others read it
    private final List<TeamEvent> events;

    // The prompts the team gets on a schedule; empty to begin with. CopyOnWriteArrayList, since jobs may be added while the team reads the list
    private final List<TeamCronJob> cronJobs;

    // The members whose prompt is running right now, in the order they started; only read and changed under the lock
    private final List<TeamMember> thinking;

    // How many turns have been started, a pass included; only read and changed under the lock
    private int turns;

    // How many turns have been started since the user last wrote, a pass included; the user's message sets it back to 0, and at maxTurns the team pauses. Only read and changed under the lock
    private int turnsWithoutUser;

    // Set by deleteAllMembers(), just before the team is deleted, so no member can be added in between and run on a team nobody can reach anymore
    private volatile boolean allMembersDeleted;

    // Set when a member's run fails (such as on a rate limit) or after maxTurns turns without the user: nobody gets a new turn until the next external event (such as the user's message) clears it;
    // turns already running may finish. Without it, a failed member would be given its turn again at once and fail over and over, and members could keep talking to each other forever
    private volatile boolean paused;

    // Why the team is paused, for the status and the log, such as "Max's run failed" or "200 turns without the user"; only used while it is paused
    private String pauseReason = "";

    // What the team is doing right now, for the UI: "Max and Sarah are thinking..." while members' prompts run, "Paused: Max's run failed" or "Paused: 200 turns without the user" while paused,
    // and "Idle" otherwise. Written by updateStatus; volatile, since other threads (such as an endpoint) read it without the lock
    private volatile String status;

    // What the team says it is working on and how far it has come, such as "Reviewing version 9, 2 of 3 parts done"; "" for none, never null. Reported by a member, usually the leader.
    // Only a label for the user, unlike the status, which the team sets itself. Volatile, since an endpoint writes it and other threads read it
    private volatile String currentTask = "";

    // How long every member's thread sleeps between checking whether there is something new for its member, in milliseconds. One second, since a member's rest is counted down by one second per tick
    private static final long MEMBER_TICK_INTERVAL_MS = 1000;

    // What the team needs the user for, in short, such as "Should I use Postgres or SQLite?"; "" when it doesn't need the user, never null.
    // Set by a member and cleared when the user writes in the discussion. Volatile, since an endpoint writes it and other threads read it
    private volatile String needsUser = "";

    // Creates a new team. It has no members yet; each one starts working when it is added.
    // id is its unique ID, a new random UUID, made by the caller since the working directory may be named after it.
    // name is what it is called, such as "Pre-game show". workingDirectory is the folder every member works in; required, and it must already exist.
    // initialTeamPrompt is the setting every member shares; "" for none, never null;
    // each member still has its own initial system prompt for who it is. maxMembers is the most members it may have;
    // adding one more throws a BertilMaxTeamMembersReachedException. maxTurns is how many turns the members may take without the user before the team pauses. maxConcurrentWorkers is how many members may work at the same time, at least 1.
    public Team(LogService logService, String id, TeamName name, String workingDirectory, String initialTeamPrompt, int maxMembers, int maxTurns, int maxConcurrentWorkers) {
        // Fail fast: without a name, the log can't tell this team from the others
        if (name == null || StringUtil.isEmpty(name.toString())) {
            throw new IllegalArgumentException("A team needs a name.");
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
        // Fail fast: a team that pauses before its first turn is a mistake in the caller
        if (maxTurns < 1) {
            throw new IllegalArgumentException("A team must allow at least one turn, not " + maxTurns + ".");
        }
        // Fail fast: with room for no turn at all, no member could ever answer
        if (maxConcurrentWorkers < 1) {
            throw new IllegalArgumentException("A team must allow at least one member to work at a time, not " + maxConcurrentWorkers + ".");
        }
        this.id = id;
        this.name = name;
        // Absolute, so it means the same folder whatever folder the server runs from; normalized, so "." or "..\other-repo" become a clean path
        this.workingDirectory = Path.of(workingDirectory).toAbsolutePath().normalize().toString();
        this.namedDirectories = new CopyOnWriteArrayList<>();
        this.initialTeamPrompt = initialTeamPrompt;
        this.logService = logService;
        this.maxMembers = maxMembers;
        this.maxTurns = maxTurns;
        this.maxConcurrentWorkers = maxConcurrentWorkers;
        this.members = new CopyOnWriteArrayList<>();
        this.events = new CopyOnWriteArrayList<>();
        this.cronJobs = new CopyOnWriteArrayList<>();
        this.thinking = new ArrayList<>();
        this.turns = 0;
        this.turnsWithoutUser = 0;
        this.allMembersDeleted = false;
        this.paused = false;
        this.status = "Idle";

        // Before the first event, so the header is at the top of the team's chat log
        this.logService.appendTeamChatHeader(this.id, this.name.toString(), this.workingDirectory, DateUtil.nowUTC());

        // The setting is the first event, so it reaches every member on its first turn
        if (!StringUtil.isEmpty(initialTeamPrompt)) {
            // The source gives the event an author in the web API ("Setting"), the same label the members see it under
            this.addEvent(new TeamEvent(TeamEvent.Type.INITIAL_TEAM_PROMPT, null, new TeamEvent.EventSource("Setting"), new TeamEvent.EventText(initialTeamPrompt)));
        }

        this.logService.info(Team.class, this.named("Team \"" + this.id + "\" started."));
    }

    // The message with the team's name in front, such as "[Pre-game show] Added member ...", the same way members do.
    private String named(String message) {
        return "[" + this.name + "] " + message;
    }

    // The team's unique ID.
    public String getID() {
        return this.id;
    }

    // What the team is called, such as "Pre-game show"; shown on the web pages and in front of every log line.
    public TeamName getName() {
        return this.name;
    }

    // Renames the team, such as from "Trip planning" to "Kenya in March"; the caller validates the name first. Logged under both names, so the log can be followed across the change.
    // The members' system prompts keep the name they were started with, since a system prompt can't change once a member has joined; the team ID in it stays right.
    // Package-private: only TeamPool.renameTeam calls it, after checking that no other team has the name.
    synchronized void setName(TeamName name) {
        // Fail fast: a blank name is a mistake in the caller, which validates it first
        if (name == null || StringUtil.isEmpty(name.toString())) {
            throw new IllegalArgumentException("A team needs a name.");
        }
        this.logService.info(Team.class, this.named("Renamed to \"" + name + "\"."));
        this.name = name;
    }

    // The folder every member works in, absolute.
    public String getWorkingDirectory() {
        return this.workingDirectory;
    }

    // The other directories the members work in, each with its name; empty when there are none, and unmodifiable.
    public List<TeamNamedDirectory> getNamedDirectories() {
        return List.copyOf(this.namedDirectories);
    }

    // Adds a named directory (already checked and made absolute by TeamService). Only before the first member joins, since each member's agent gets its directories (--add-dir) and system prompt when it is created.
    // Throws a BertilBadRequestException when the team has members, has a directory with the same name (ignoring case), or already has the most named directories.
    public synchronized void addNamedDirectory(TeamNamedDirectory namedDirectory) throws BertilBadRequestException {
        // A member's agent can't learn about a directory afterwards, so a late one would be silently ignored by the members
        if (!this.members.isEmpty()) {
            throw new BertilBadRequestException("Named directories must be added before the first member, since the members get them when they are created.");
        }
        if (this.namedDirectories.size() >= MAX_NAMED_DIRECTORIES) {
            throw new BertilBadRequestException("A team may have at most " + MAX_NAMED_DIRECTORIES + " named directories.");
        }
        // Names are how the prompts refer to a directory, so two the same would be ambiguous
        for (TeamNamedDirectory existing : this.namedDirectories) {
            if (existing.getName().equalsIgnoreCase(namedDirectory.getName())) {
                throw new BertilBadRequestException("The team already has a named directory called \"" + existing.getName() + "\"; the names must differ, ignoring case.");
            }
        }
        this.namedDirectories.add(namedDirectory);
        this.logService.info(Team.class, this.named("Added the named directory \"" + namedDirectory.getName() + "\": " + namedDirectory.getDirectory()));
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

    // How many members may work at the same time.
    public int getMaxConcurrentWorkers() {
        return this.maxConcurrentWorkers;
    }

    // Adds a member and starts its thread, so it gets its first turn at once if it has something to answer (its initial prompt, or what was said before it joined).
    // Throws a BertilMaxTeamMembersReachedException when the team already has its maximum number of members, and a BertilDuplicateTeamMemberNameException when a member has the same name.
    // Synchronized with deleteAllMembers(), so no member can be added while the team is being deleted.
    public synchronized void addMember(TeamMember member) throws BertilMaxTeamMembersReachedException, BertilDuplicateTeamMemberNameException {

        // Fail fast: the team is being deleted, so a new member would run on a team nobody can reach
        if (this.allMembersDeleted) {
            throw new IllegalStateException("Team \"" + this.id + "\" is being deleted, so no member can be added.");
        }

        // Stopped members still count: the cap is on how many the team has had, so the list can't grow past it
        if (this.members.size() >= this.maxMembers) {
            throw new BertilMaxTeamMembersReachedException("Team \"" + this.name + "\" already has its maximum of " + this.maxMembers + " members, so \"" + member.getName() + "\" was not added.");
        }

        // Checked here, under the lock, so two members added at once can't both get the same name; names match ignoring case and spaces around them
        for (TeamMember existing : this.members) {
            if (existing.getName().toString().trim().equalsIgnoreCase(member.getName().toString().trim())) {
                throw new BertilDuplicateTeamMemberNameException("Team \"" + this.name + "\" already has a member called \"" + existing.getName() + "\", so \"" + member.getName() + "\" can't be added; names must be different, ignoring case.");
            }
        }

        // An event, so the others and the UI see who joined; the new member leaves it out of its own prompts, like its own messages.
        // Not to be acted on: otherwise everyone would take a turn just to say hello
        this.addEvent(new TeamEvent(TeamEvent.Type.MEMBER_JOINED, member, null, new TeamEvent.EventText(member.getNameWithTitle() + " joined the team.")));

        this.logService.info(Team.class, this.named("Added member \"" + member.getName() + "\" (" + member.getID() + ")."));

        this.members.add(member);

        // Started last, so the member can't take a turn before its joined event is in place. The member owns the thread, so killing the member stops it too.
        // Named after the team and the member, so it is easy to find in thread dumps and the debugger
        member.startThread(() -> this.runMember(member), this.name + " / " + member.getName());
    }

    // Adds an event from outside the discussion, such as a game feed ("Game feed") or a script; every member gets it on its next turn. A human the team works for writes with addUserMessage instead.
    // The text is a TeamEvent.EventText, so its length is checked by its own type before it gets here; the event keeps that type.
    // Gives the members something to answer, so external systems can trigger them, and resumes a paused one.
    // Synchronized with the pause in failTurn, so an event that arrives while a run fails can't be followed by a pause that ignores it.
    public synchronized void addExternalEvent(TeamEvent.EventSource source, TeamEvent.EventText text) {

        // Someone from outside spoke, so the members get to try again
        if (this.paused) {
            this.paused = false;
            this.updateStatus();
            this.logService.info(Team.class, this.named("The discussion resumes, since an external event came from \"" + source + "\"."));
        }

        this.addEvent(new TeamEvent(TeamEvent.Type.EXTERNAL_EVENT, null, source, text));
        this.logService.info(Team.class, this.named("[" + source + "]: " + text.toString()));
    }

    // Adds a message from a human the team works for, such as the user writing on the team page; every member gets it on its next turn, and a resting member at once.
    // The person answered, so the team no longer waits for them, the members get maxTurns new turns, and a paused team resumes. Recognized by its type, USER_MESSAGE, not by the name, since several people may write.
    // Synchronized with the pause in failTurn, like addExternalEvent.
    public synchronized void addUserMessage(TeamEvent.UserName userName, TeamEvent.EventText text) {

        this.needsUser = "";
        this.turnsWithoutUser = 0;

        if (this.paused) {
            this.paused = false;
            this.updateStatus();
            this.logService.info(Team.class, this.named("The discussion resumes, since " + userName + " wrote."));
        }

        this.addEvent(new TeamEvent(TeamEvent.Type.USER_MESSAGE, null, new TeamEvent.EventSource(userName.toString()), text));
        this.logService.info(Team.class, this.named("[" + userName + " (User)]: " + text.toString()));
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
    // Adds an event, so the UI shows it; not visible for agents, since cron jobs are not the members' concern. Throws when the job already has that value, so the caller knows nothing changed.
    public synchronized void setCronJobEnabled(TeamCronJob cronJob, boolean enabled) throws BertilBadRequestException {
        // Fail fast: a job of another team is a mistake in the caller
        if (!this.cronJobs.contains(cronJob)) {
            throw new IllegalArgumentException("Cron job \"" + cronJob.getID() + "\" does not belong to team \"" + this.name + "\".");
        }
        if (cronJob.isEnabled() == enabled) {
            throw new BertilBadRequestException("The cron job \"" + cronJob.getName() + "\" is already " + (enabled ? "enabled" : "disabled") + ".");
        }
        cronJob.setEnabled(enabled);
        String text = "The cron job \"" + cronJob.getName() + "\" is now " + (enabled ? "enabled" : "disabled") + ".";
        this.addEvent(new TeamEvent(TeamEvent.Type.CRON_JOB_ENABLED_UPDATED, null, null, new TeamEvent.EventText(text)));
        this.logService.info(Team.class, this.named(text));
    }

    // Runs a cron job: adds its prompt as an event from "Cron job" and notes when it ran; every member gets it on its next turn.
    // Unlike an external event it doesn't resume a paused team, so a job that runs every minute can't retry a failing run (such as on a rate limit) over and over.
    public synchronized void addCronJobEvent(TeamCronJob cronJob) {
        cronJob.setLastRun(DateUtil.nowUTC());
        this.addEvent(new TeamEvent(TeamEvent.Type.CRON_JOB, null, CRON_JOB_SOURCE, new TeamEvent.EventText(cronJob.getPrompt())));
        this.logService.info(Team.class, this.named("[" + CRON_JOB_SOURCE + " \"" + cronJob.getName() + "\" " + cronJob.getCronPattern().getPattern() + "]: " + cronJob.getPrompt()));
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

    // Puts one of the team's members on call or takes it off call: a member that is off call gets no turns (one already running finishes).
    // Throws a BertilTeamMemberOnCallUnchangedException when the member already is on call or off call, so the caller knows nothing changed.
    // Adds an event, so the UI shows it; not visible for agents, so it is never part of their prompts.
    // A member put on call again gets its turn on its next tick if it missed something.
    public synchronized void setMemberOnCall(TeamMember member, boolean onCall) throws BertilTeamMemberOnCallUnchangedException {
        // Fail fast: a member of another team is a mistake in the caller
        if (!this.members.contains(member)) {
            throw new IllegalArgumentException("\"" + member.getName() + "\" is not a member of team \"" + this.name + "\".");
        }
        if (member.isOnCall() == onCall) {
            throw new BertilTeamMemberOnCallUnchangedException("Member \"" + member.getName() + "\" is already " + (onCall ? "on call" : "off call") + ".");
        }
        member.setOnCall(onCall);
        String text = member.getName() + " is now " + (onCall ? "on call" : "off call") + ".";
        this.addEvent(new TeamEvent(TeamEvent.Type.MEMBER_ON_CALL_UPDATED, null, null, new TeamEvent.EventText(text)));
        this.logService.info(Team.class, this.named(text));
    }

    // Sets what one of the team's members says it is working on, "" to clear it, and adds an event so people can follow it; agents are never told, and nobody gets a turn.
    // Reporting the same task again changes nothing, so the discussion isn't filled with repeats.
    public synchronized void setMemberCurrentTask(TeamMember member, String currentTask) {
        // Fail fast: a member of another team is a mistake in the caller
        if (!this.members.contains(member)) {
            throw new IllegalArgumentException("\"" + member.getName() + "\" is not a member of team \"" + this.name + "\".");
        }
        if (member.getCurrentTask().equals(currentTask)) {
            return;
        }
        member.setCurrentTask(currentTask);
        String text = currentTask.isEmpty() ? member.getName() + " cleared its current task." : member.getName() + "'s current task is now: " + currentTask;
        this.addEvent(new TeamEvent(TeamEvent.Type.MEMBER_TASK_UPDATED, null, null, new TeamEvent.EventText(text)));
        this.logService.info(Team.class, this.named(text));
    }

    // Adds the event to the discussion and to the team's chat log; every event goes through here, so the log is complete. Synchronized, so the log has them in the same order.
    private synchronized void addEvent(TeamEvent event) {
        this.events.add(event);
        // A member is shown with its title, a person the team works for with "(User)", an event from outside with its source; an update, such as a member going off call, has none
        String author = "";
        if (event.getAuthor() != null) {
            author = event.getAuthor().getNameWithTitle();
        } else if (event.getType() == TeamEvent.Type.USER_MESSAGE) {
            author = event.getSource() + " (User)";
        } else if (event.getSource() != null) {
            author = event.getSource().toString();
        }
        this.logService.appendTeamChat(this.id, event.getTime(), event.getType().name(), author, event.getText().toString());
    }

    // What each member's own thread does, once per tick from when it joins until the member is killed: checks whether there is something new for the member, and if so gives it a turn.
    // Nothing wakes the threads: a new event is simply there the next time each of them checks.
    private void runMember(TeamMember member) {

        // A killed member's agent refuses every prompt for good, so its thread stops too
        while (member.getStatus() != TeamMemberStatus.KILLED) {

            String reason = this.startTurn(member);

            if (reason.isEmpty()) {
                try {
                    this.takeTurn(member);
                } catch (RuntimeException exception) {
                    // A bug, not a failed run; caught, so the member's thread doesn't quietly die and leave a member that never answers again
                    this.logService.exception(exception);
                    this.failTurn(member, "Unexpected error: " + exception.getMessage(), this.events.size());
                } finally {
                    this.finishTurn(member);
                }
            } else {
                // Logged every tick, so the log answers why a member is quiet
                this.logService.info(Team.class, this.named("\"" + member.getName() + "\" doesn't act, since " + reason + "."));
            }

            // Also after a turn, which gives a waiting member the chance to take the free place first
            // An interrupt means the member was killed (TeamMember.kill), so the thread stops at once instead of waiting for the loop condition
            try {
                Thread.sleep(MEMBER_TICK_INTERVAL_MS);
            } catch (InterruptedException exception) {
                break;
            }

            member.countDownRest();

        }

        this.logService.info(Team.class, this.named("\"" + member.getName() + "\" stops, since it was killed."));

    }

    // Starts the member's turn if it has something new to answer and there is room for it: returns "" when the turn has started, otherwise why not, such as "it is off call".
    // The check and taking the place happen under the same lock, so two members can't both take the last place.
    private synchronized String startTurn(TeamMember member) {

        // After maxTurns turns without the user the team pauses, so members can't keep talking to each other forever; the turns still running may finish, and the user's next message resumes it
        if (this.turnsWithoutUser >= this.maxTurns && !this.paused) {
            this.pause(this.maxTurns + " turns without the user");
        }

        String reason = this.getReasonNotToAct(member);
        if (!reason.isEmpty()) {
            // Such as a member taken off call while it waited
            member.setStatusBetweenTurns(TeamMemberStatus.IDLE);
            return reason;
        }

        // It passed on its last turns, so it rests and gets what is written meanwhile in one turn. Not when the user wrote something, so the user never waits for a resting member.
        // Not WAITING, so it doesn't keep a free place from the others
        if (member.isResting() && !this.hasNewFromUser(member)) {
            member.setStatusBetweenTurns(TeamMemberStatus.RESTING);
            return "it rests for " + member.getRestingSecondsLeft() + " more seconds after passing " + member.getPassesInARow() + " time" + (member.getPassesInARow() == 1 ? "" : "s") + " in a row";
        }

        // No free place, so the member waits and tries again every tick
        if (this.thinking.size() >= this.maxConcurrentWorkers) {
            member.setStatusBetweenTurns(TeamMemberStatus.WAITING);
            return this.thinking.size() + " of " + this.maxConcurrentWorkers + " members are already working";
        }

        // There is a free place, but it goes to the one who has been quiet the longest, so nobody can be passed over again and again
        TeamMember first = this.getWaitingLongerThan(member);
        if (first != null) {
            member.setStatusBetweenTurns(TeamMemberStatus.WAITING);
            return first.getName() + " is waiting too and goes first, since its last turn ended longer ago";
        }

        member.setStatusBetweenTurns(TeamMemberStatus.IDLE);
        this.thinking.add(member);
        this.turns++;
        this.turnsWithoutUser++;
        this.updateStatus();
        this.logService.info(Team.class, this.named("Turn " + this.turns + " (" + this.turnsWithoutUser + " of " + this.maxTurns + " without the user): \"" + member.getName() + "\"."));
        return "";
    }

    // Whether a person the team works for has written something the member has not been sent yet.
    private boolean hasNewFromUser(TeamMember member) {
        for (TeamEvent event : this.newEventsFor(member, this.events.size())) {
            if (event.getType() == TeamEvent.Type.USER_MESSAGE) {
                return true;
            }
        }
        return false;
    }

    // Another member who is waiting for a free place and whose last turn ended before this member's, or who has not had a turn yet when this one has; null when there is none.
    // Only those waiting count: anyone else has nothing to start a turn for, so letting them go first would leave the place empty. Of two who have not had a turn, neither goes first.
    private TeamMember getWaitingLongerThan(TeamMember member) {
        LocalDateTime lastTurnEnded = member.getLastTurnEnded();
        if (lastTurnEnded == null) {
            return null;
        }
        for (TeamMember other : this.members) {
            if (other == member || other.getStatus() != TeamMemberStatus.WAITING) {
                continue;
            }
            if (other.getLastTurnEnded() == null || other.getLastTurnEnded().isBefore(lastTurnEnded)) {
                return other;
            }
        }
        return null;
    }

    // Notes that the member's turn is over, whether it answered, passed or failed.
    private synchronized void finishTurn(TeamMember member) {
        this.thinking.remove(member);
        member.setLastTurnEnded(DateUtil.nowUTC());
        this.updateStatus();
    }

    // Works out the status from what is going on; called under the lock every time that changes.
    private void updateStatus() {
        if (this.paused) {
            this.status = "Paused: " + this.pauseReason;
        } else if (this.thinking.isEmpty()) {
            this.status = "Idle";
        } else {
            // "Max is thinking...", "Max and Sarah are thinking..." or "Max, Sarah and Tom are thinking..."
            List<String> names = new ArrayList<>();
            for (TeamMember member : this.thinking) {
                names.add(member.getName().toString());
            }
            String last = names.remove(names.size() - 1);
            this.status = names.isEmpty() ? last + " is thinking..." : String.join(", ", names) + " and " + last + " are thinking...";
        }
    }

    // Why the member doesn't take a turn now, for the log, such as "it is off call"; "" when it should take one.
    // It takes one when it has something to answer: its first turn when it has an initial prompt (so the prompt is delivered), or an event by someone else it has not been sent.
    // A member without an initial prompt waits until there is something to answer, such as the user's first message.
    // Only events that should be acted on count; the others (such as a join or a failed run) are passed on with the next prompt, but give nobody a turn.
    private String getReasonNotToAct(TeamMember member) {
        if (this.paused) {
            return "the team is paused: " + this.pauseReason;
        }
        if (!member.isOnCall()) {
            return "it is off call";
        }
        if (!member.hasHadTurn() && !StringUtil.isEmpty(member.getInitialPrompt())) {
            return "";
        }
        List<TeamEvent> newEvents = this.newEventsFor(member, this.events.size());
        for (TeamEvent event : newEvents) {
            if (event.shouldBeActedOn()) {
                return "";
            }
        }
        if (newEvents.isEmpty()) {
            return "there is nothing new from anyone else";
        }
        // Such as "there are only notes it needn't answer (MEMBER_JOINED, MEMBER_ERROR)"
        List<String> types = new ArrayList<>();
        for (TeamEvent event : newEvents) {
            if (!types.contains(event.getType().name())) {
                types.add(event.getType().name());
            }
        }
        return "there are only notes it needn't answer (" + String.join(", ", types) + ")";
    }

    // The events among the team's first eventCount that the member has not been sent yet, leaving out its own messages, which it already knows, and those not visible for agents.
    private List<TeamEvent> newEventsFor(TeamMember member, int eventCount) {
        List<TeamEvent> newEvents = new ArrayList<>();
        for (int i = member.getReadEvents(); i < eventCount; i++) {
            TeamEvent event = this.events.get(i);
            if (event.getAuthor() != member && event.isVisibleForAgents()) {
                newEvents.add(event);
            }
        }
        return newEvents;
    }

    // Gives the member one turn, on its own thread and without the lock, so the others go on meanwhile: sends it what is new, waits for the answer and adds the answer as an event, unless it passed.
    private void takeTurn(TeamMember member) {

        // Counted once, so the events others add from here on, also while the prompt is built, are new on the member's next turn, and none is sent twice
        int eventCount = this.events.size();
        String prompt = this.buildPrompt(member, eventCount);

        AgentResult result;
        try {
            result = member.prompt(prompt);
        } catch (BertilException exception) {
            // A prompt killed by TeamMember.kill() throws too, but that is expected, not a failure
            if (member.getStatus() == TeamMemberStatus.KILLED) {
                return;
            }
            this.logService.error(Team.class, this.named("\"" + member.getName() + "\" could not take the turn: " + exception.getMessage() + " " + exception.getMetadata()));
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
            member.restAfterPass();
            this.logService.info(Team.class, this.named("\"" + member.getName() + "\" passed."));
            return;
        }

        member.clearRest();
        this.addEvent(new TeamEvent(TeamEvent.Type.MEMBER_MESSAGE, member, null, new TeamEvent.EventText(text)));
        this.logService.info(Team.class, this.named("[" + member.getName() + "]: " + text));
    }

    // After a failed run: posts the reason (when there is one) so the user and the other members see it, and pauses the team until the next external event. The other members' running turns finish, but nobody starts a new one.
    // The member's events stay unread, so it is sent them again on its next turn. The error is not to be acted on, so failing members can't keep giving each other turns in a loop.
    // eventCount is how many events there were when the turn started; an external event after that means someone already answered the failure, so the team doesn't pause.
    // Synchronized with addExternalEvent, so an external event can't slip in between the check and the pause.
    private synchronized void failTurn(TeamMember member, String reason, int eventCount) {

        // A killed member's turn ends with an error too, but nobody is left to read it
        if (member.getStatus() == TeamMemberStatus.KILLED) {
            return;
        }

        if (!StringUtil.isEmpty(reason)) {
            this.addEvent(new TeamEvent(TeamEvent.Type.MEMBER_ERROR, member, null, new TeamEvent.EventText(reason.trim())));
        }

        for (int i = eventCount; i < this.events.size(); i++) {
            if (this.events.get(i).getType() == TeamEvent.Type.EXTERNAL_EVENT || this.events.get(i).getType() == TeamEvent.Type.USER_MESSAGE) {
                this.logService.warning(Team.class, this.named("\"" + member.getName() + "\"'s run failed: " + reason + " An external event came during the run, so the discussion goes on."));
                return;
            }
        }

        this.logService.warning(Team.class, this.named("\"" + member.getName() + "\"'s run failed: " + reason));
        this.pause(member.getName() + "'s run failed");
    }

    // Pauses the team with the reason, such as "Max's run failed": nobody starts a new turn until the next external event resumes it. Called under the lock.
    private void pause(String reason) {
        this.paused = true;
        this.pauseReason = reason;
        this.updateStatus();
        this.logService.warning(Team.class, this.named("The discussion is paused until the next external event: " + reason + "."));
    }

    // The prompt for the member's turn, with the new ones among the team's first eventCount events: its initial prompt on the first turn, then the new events as plain text lines, then whose turn it is and what the user sees as its current task.
    // Plain text rather than JSON, since it reads like a conversation to the agent and uses fewer tokens.
    private String buildPrompt(TeamMember member, int eventCount) {

        StringBuilder prompt = new StringBuilder();

        // The initial prompt is the member's own brief, given when it was added (such as "You review the code for security issues."), and it opens its first turn.
        // Sent only until a turn succeeds, since the conversation keeps it after that; a failed first run gets it again on the next try.
        if (!member.hasHadTurn() && !StringUtil.isEmpty(member.getInitialPrompt())) {
            prompt.append(member.getInitialPrompt()).append("\n\n");
        }

        prompt.append(PromptGenerationUtil.buildPromptForMemberTurn(this.newEventsFor(member, eventCount), member.getCurrentTask(), PASS));

        return prompt.toString();
    }

    // Deletes every member (see deleteMember), so nothing of the team runs anymore. Called by TeamPool.deleteTeam just before the team is removed from the pool;
    // no member can be added afterwards. Calling it again does nothing.
    public synchronized void deleteAllMembers() {

        if (this.allMembersDeleted) {
            return;
        }
        this.allMembersDeleted = true;

        // Logged first, while the members and their totals are still there
        this.logService.info(Team.class, this.named("Deleting every member of team \"" + this.id + "\": " + this.members.size() + " members, " + this.events.size() + " events, " + this.getTotalTurns() + " agent turns and $" + NumberUtil.toPlainString(this.getTotalCost(), 8) + "."));

        // The list is a CopyOnWriteArrayList, so removing members while looping over it is safe
        for (TeamMember member : this.members) {
            this.deleteMember(member);
        }
    }

    // Deletes one member: kills it (its agent, with any running prompt, and its thread, which stops at once) and removes it from the team. Its messages stay in the events.
    private synchronized void deleteMember(TeamMember member) {
        member.kill();
        this.members.remove(member);
    }

    // What the team is doing right now: "Max and Sarah are thinking...", "Paused: Max's run failed", "Paused: 200 turns without the user" or "Idle".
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
    // Synchronized with addExternalEvent(), which clears it when the user writes. The newest question replaces an older one.
    public synchronized boolean setNeedsUser(String needsUser) {
        boolean isNew = !needsUser.isEmpty() && !needsUser.equals(this.needsUser);
        this.needsUser = needsUser;
        if (isNew) {
            this.logService.info(Team.class, this.named("Needs the user: " + needsUser));
        }
        return isNew;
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

    // The name of a team, such as "Trip planning"; validate() checks its length. Its own type so the rules of a team's name are kept in one place, since it comes from the user.
    public static class TeamName extends AtomicString {

        // Takes the name of the team, as the request or the team template gave it.
        public TeamName(String value) {
            super(value);
        }

        // The fewest characters the name may have.
        @Override
        public int getMinLength() {
            // The fewest characters a team's name may have: 3, so it can be told apart in the log and on the web pages
            return 3;
        }

        // The most characters the name may have.
        @Override
        public int getMaxLength() {
            // The most characters a team's name may have, so a name can't fill a log line, a toast or every member's system prompt
            return 128;
        }

    }

    // The working directory of a team as a request or a template gives it, which may hold "{teamID}"; validate() checks that it is written like a path.
    public static class WorkingDirectory extends AtomicDirectoryString {

        // Takes the path, as the request or the team template gave it.
        public WorkingDirectory(String value) {
            super(value);
        }

    }

}
