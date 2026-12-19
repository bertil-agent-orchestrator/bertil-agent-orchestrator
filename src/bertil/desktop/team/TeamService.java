package bertil.desktop.team;

import bertil.claudewrapper.process.ProcessService;
import bertil.desktop.configuration.Configuration;
import bertil.desktop.exceptions.BadRequestException;
import bertil.desktop.log.LogService;
import bertil.desktop.team.exceptions.DuplicateTeamMemberNameException;
import bertil.desktop.team.exceptions.MaxTeamMembersReachedException;

import java.io.File;
import java.nio.file.Path;

// Creates teams and members with Bertil Desktop's standard settings, so the endpoints only say what to create, not how.
// Every team it creates is added to the pool and started.
public class TeamService {

    // The most members a team may have, so a team can't start an unlimited number of claude processes
    private static final int MAX_MEMBERS = 24;

    private final Configuration configuration;
    private final LogService logService;
    private final TeamPool pool;

    // One process service for every member, since every prompt runs its own claude process
    private final ProcessService claudeProcessService;

    // The members' permissions (claude-settings.json): the tools of a general coding agent, all of Bash included (curl for the team API), but no git push
    private final String claudeSettingsFilePath;

    // Takes the settings (the limits and the server's port), the log, the pool every team is added to, and the process service every member runs claude through.
    public TeamService(Configuration configuration, LogService logService, TeamPool pool, ProcessService claudeProcessService) {
        this.configuration = configuration;
        this.logService = logService;
        this.pool = pool;
        this.claudeProcessService = claudeProcessService;
        // Absolute, so claude finds the file whatever folder it runs in
        this.claudeSettingsFilePath = Path.of("claude-settings.json").toAbsolutePath().toString();
    }

    // Creates a team with no members, adds it to the pool and starts it; members are added afterwards, such as from a team template, and until then the team is idle.
    // workingDirectory is the folder every member of the team works in, such as a repository to review; it must already exist, or a BadRequestException says so.
    // initialTeamPrompt is the setting every member shares, which gives each member a turn as soon as it joins; "" for none, never null.
    public Team createTeam(String label, String workingDirectory, String initialTeamPrompt) throws BadRequestException {
        // Checked here too, since the folder usually comes from the user, so a wrong one is a 400 with a message rather than a 500
        if (!new File(workingDirectory).isDirectory()) {
            throw new BadRequestException("The working directory \"" + workingDirectory + "\" is not an existing folder on this machine.");
        }
        Team team = new Team(this.logService, label, TeamType.ROUND_ROBIN, workingDirectory, initialTeamPrompt, MAX_MEMBERS, this.configuration.getTeamMaxTurns());
        this.pool.addTeam(team);
        team.start();
        return team;
    }

    // Adds a member called name to the team, running modelName with modelEffort (such as "opus" and "high"); title ("" for none, never null) is what it does in the team, such as "Back-end developer".
    // initialPrompt ("" for none, never null) is its brief for its first turn, such as "You review the code for security issues.".
    // currentTask ("" for none, never null) is what it should start working on, such as "Review WebServerService"; it can be changed later with Team.setMemberCurrentTask.
    // It joins with the whole discussion so far, which it gets on its first turn. Throws when the team already has its maximum of members, or a member with the same name (ignoring case).
    public TeamMember createTeamMember(Team team, String name, String title, String modelName, String modelEffort, String initialPrompt, String currentTask) throws MaxTeamMembersReachedException, DuplicateTeamMemberNameException {
        TeamMember member = this.newMember(team, name, "Your name is " + name + ".", title, modelName, modelEffort, initialPrompt);
        team.addMember(member, currentTask);
        return member;
    }

    // A member of the team with the standard settings; nothing runs until its team gives it a turn.
    // The team's label and ID, how the turns work and the server's address are added to the member's system prompt, so the member always knows which team it is in (the user who adds a member never sees the ID).
    // In the system prompt rather than the first prompt, since it is sent on every run and survives Claude Code compacting the conversation.
    // The model and effort are the member's own, given by the caller, so each member can run a different one.
    private TeamMember newMember(Team team, String name, String initialSystemPrompt, String title, String modelName, String modelEffort, String initialPrompt) {
        initialSystemPrompt += "\nYou are a member of the team \"" + team.getLabel() + "\" (team ID " + team.getID() + ").";
        // How the turns work (see Team.run), so the members can plan around it, such as handing out all work at once instead of waiting for an answer during their own turn
        initialSystemPrompt += "\nThe team works round robin: the members take turns one at a time, in the order they joined, and never work at the same time.";
        initialSystemPrompt += " On your turn you get everything written since your last turn, and what you reply reaches the others on their turns, so you can't get an answer from them during your own turn.";
        initialSystemPrompt += " A member with nothing new to answer, or who is off call, is skipped.";
        // The server's address, since a team template can't know the port: a template whose members call the team API (such as example_software_team.json) documents the endpoints itself
        initialSystemPrompt += "\nThe Bertil Desktop server that runs your team is at http://127.0.0.1:" + this.configuration.getWebserverPort() + "/.";
        return new TeamMember(
                this.logService,
                this.claudeProcessService,
                name,
                title,
                // Every member works in its team's folder
                team.getWorkingDirectory(),
                modelName,
                modelEffort,
                this.configuration.getAgentMaxTurns(),
                this.configuration.getAgentMaxBudgetUSD(),
                this.claudeSettingsFilePath,
                initialSystemPrompt,
                initialPrompt
        );
    }

}
