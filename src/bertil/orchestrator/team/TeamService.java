package bertil.orchestrator.team;

import bertil.agentinstance.AgentInstance;
import bertil.agentinstance.claude.ClaudeAgentInstance;
import bertil.claudewrapper.process.ProcessService;
import bertil.orchestrator.configuration.Configuration;
import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.log.LogService;
import bertil.orchestrator.team.exceptions.BertilDuplicateTeamMemberNameException;
import bertil.orchestrator.team.exceptions.BertilMaxTeamMembersReachedException;

import bertil.orchestrator.teamtemplate.TeamTemplate;
import bertil.orchestrator.cron.CronPattern;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.utils.PromptGenerationUtil;
import bertil.orchestrator.utils.StringUtil;
import bertil.orchestrator.utils.UUIDUtil;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// Creates teams and members with Bertil Agent Orchestrator's standard settings, so the endpoints only say what to create, not how.
// Every team it creates is added to the pool, and every member starts working as soon as it is added.
public class TeamService {

    // The most members a team may have, so a team can't start an unlimited number of agents
    private static final int MAX_MEMBERS = 24;

    private final Configuration configuration;
    private final LogService logService;
    private final TeamPool pool;

    // In a working directory, stands for the new team's ID, such as "team-workspaces/{teamID}", since whoever creates a team can't know it
    private static final String TEAM_ID_PLACEHOLDER = "{teamID}";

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

    // Creates a team with no members, and adds it to the pool; members are added afterwards, such as from a team template, and until then the team is idle.
    // name is what the team is called; another team with the same name, ignoring case, gives a BertilDuplicateTeamNameException (a 400).
    // workingDirectory is the folder every member of the team works in, such as a repository to review; it must already exist, or a BertilBadRequestException says so.
    // The exception is a path with "{teamID}" in it, such as "team-workspaces/{teamID}": the new team's ID is filled in and the folder is created.
    // initialTeamPrompt is the setting every member shares, which gives each member a turn as soon as it joins; "" for none, never null.
    // maxConcurrentWorkers is how many members may work at the same time, at least 1, or a BertilBadRequestException says so.
    public Team createTeam(Team.TeamName name, Team.WorkingDirectory workingDirectory, String initialTeamPrompt, int maxConcurrentWorkers) throws BertilBadRequestException {
        // Checked here too, since the number usually comes from the user
        if (maxConcurrentWorkers < 1) {
            throw new BertilBadRequestException("\"maxConcurrentWorkers\" must be at least 1, not " + maxConcurrentWorkers + ".");
        }
        // Checked before the team is built, so a name that is taken leaves no chat log behind; addTeam checks again under the pool's lock
        this.pool.checkNameIsFree(name, null);
        // Made here rather than by the team, since the working directory may be named after it
        String teamID = UUIDUtil.generate();
        // Last of the checks, since it may create a folder, which a refused team must not leave behind
        String folder = this.prepareWorkingDirectory(workingDirectory.toString(), teamID);
        Team team = new Team(this.logService, teamID, name, folder, initialTeamPrompt, MAX_MEMBERS, this.configuration.getTeamMaxTurns(), maxConcurrentWorkers);
        this.pool.addTeam(team);
        return team;
    }

    // The team's working directory: a path with the placeholder gets the team's ID filled in and is created; any other path must already exist, so a mistyped one is still an error.
    private String prepareWorkingDirectory(String workingDirectory, String teamID) throws BertilBadRequestException {
        String folder = workingDirectory.replace(TEAM_ID_PLACEHOLDER, teamID);
        // Only a path with the placeholder is created
        if (workingDirectory.contains(TEAM_ID_PLACEHOLDER)) {
            // The path comes from the request or a template, so one that can't be created is a 400 with the reason
            try {
                Files.createDirectories(Path.of(folder));
            } catch (IOException | InvalidPathException exception) {
                throw new BertilBadRequestException("The working directory \"" + folder + "\" could not be created: " + exception.getMessage());
            }
        }
        // Checked here, since the folder usually comes from the user, so a wrong one is a 400 with a message rather than a 500
        if (!new File(folder).isDirectory()) {
            throw new BertilBadRequestException("The working directory \"" + folder + "\" is not an existing folder on this machine.");
        }
        return folder;
    }

    // Creates a team from a team template with the template's own values and no first message; used at startup for the templates with autoCreate.
    public Team createTeamFromTemplate(TeamTemplate template) throws BertilException {
        return this.createTeamFromTemplate(template, null, "");
    }

    // Creates a team from a team template: its name, working directory (or the project folder when it has none), max concurrent workers, named directories, prompt as the setting,
    // and its members and cron jobs, in the template's order. name replaces the template's, null to keep it.
    // userMessage is the user's first message ("" for none, never null), posted under the configured user name before any member joins, so their first turns answer it.
    // Throws when the team, the message, a member or a cron job can't be created, such as when the working directory doesn't exist, and then no team is left behind.
    public Team createTeamFromTemplate(TeamTemplate template, Team.TeamName name, String userMessage) throws BertilException {
        Team.TeamName teamName = name == null ? new Team.TeamName(template.name) : name;
        // Checked like create-team does
        teamName.validate();
        Team.WorkingDirectory folder = new Team.WorkingDirectory(StringUtil.isEmpty(template.workingDirectory) ? this.configuration.getDefaultWorkingDirectory() : template.workingDirectory);
        folder.validate();
        // The message and its author are checked before the team exists, so a bad one leaves nothing behind
        TeamEvent.UserName userName = new TeamEvent.UserName(this.configuration.getUserName());
        TeamEvent.EventText firstMessage = new TeamEvent.EventText(userMessage);
        if (!userMessage.isEmpty()) {
            userName.validate();
            firstMessage.validate();
        }
        Team team = this.createTeam(teamName, folder, template.prompt, template.maxConcurrentWorkers);
        // A team that fails halfway (such as a missing named directory) is deleted again, so no half-built team stays in the pool
        try {
            // Before the members, since each member gets the team's named directories when it is created
            for (TeamTemplate.NamedDirectory namedDirectory : template.namedDirectories) {
                this.createTeamNamedDirectory(team, namedDirectory.name, namedDirectory.directory, namedDirectory.description);
            }
            // Before the members, so the message is part of what each one reads on its first turn
            if (!userMessage.isEmpty()) {
                team.addUserMessage(userName, firstMessage);
            }
            for (TeamTemplate.Member member : template.members) {
                TeamMember.TeamMemberName memberName = new TeamMember.TeamMemberName(member.name);
                // Checked like create-team-member does, so a template can't add a name that is too long
                memberName.validate();
                this.createTeamMember(team, memberName, member.title, member.modelName, member.modelEffort, member.ttsEnabled, member.prompt);
            }
            for (TeamTemplate.CronJob cronJob : template.cronJobs) {
                team.addCronJob(new TeamCronJob(cronJob.name, new CronPattern(cronJob.pattern), cronJob.prompt));
            }
        } catch (BertilException | RuntimeException exception) {
            this.pool.deleteTeam(team);
            throw exception;
        }
        this.logService.info(TeamService.class, "Created the team \"" + team.getName() + "\" (" + team.getID() + ") from its team template, with " + template.members.size() + " members and " + template.cronJobs.size() + " cron jobs.");
        return team;
    }

    // Adds a named directory to the team: name is the short label the prompts use, such as "app"; directory is the directory it stands for, which must exist (a relative one is read from the team's working directory);
    // description is what it is for, "" for none, never null. Only before the team's first member, and the names must differ ignoring case, at most 24; or a BertilBadRequestException says so.
    public TeamNamedDirectory createTeamNamedDirectory(Team team, String name, String directory, String description) throws BertilBadRequestException {
        // The name and description go into every member's system prompt, so their limits are checked first
        TeamNamedDirectory.validate(name, description);
        Path path;
        try {
            path = Path.of(team.getWorkingDirectory()).resolve(directory).toAbsolutePath().normalize();
        } catch (InvalidPathException exception) {
            throw new BertilBadRequestException("The directory \"" + directory + "\" of the named directory \"" + name + "\" is not a valid path.");
        }
        // Checked here, since the directory usually comes from the user, so a wrong one is a 400 with a message
        if (!path.toFile().isDirectory()) {
            throw new BertilBadRequestException("The directory \"" + path + "\" of the named directory \"" + name + "\" is not an existing directory on this machine.");
        }
        TeamNamedDirectory namedDirectory = new TeamNamedDirectory(name, path.toString(), description);
        team.addNamedDirectory(namedDirectory);
        return namedDirectory;
    }

    // Adds a member called name to the team, running modelName with modelEffort (such as "opus" and "high"); title ("" for none, never null) is what it does in the team, such as "Back-end developer". ttsEnabled says whether its messages are read aloud.
    // initialPrompt ("" for none, never null) is its brief for its first turn, such as "You review the code for security issues.".
    // It joins with the whole discussion so far, which it gets on its first turn. Throws when the team already has its maximum of members, or a member with the same name (ignoring case).
    public TeamMember createTeamMember(Team team, TeamMember.TeamMemberName name, String title, String modelName, String modelEffort, boolean ttsEnabled, String initialPrompt) throws BertilMaxTeamMembersReachedException, BertilDuplicateTeamMemberNameException {
        // Under the team's lock (Team's own methods use the same one), so a named directory can't be added between reading the list for the member and the member joining
        synchronized (team) {
            TeamMember member = this.newMember(team, name, title, modelName, modelEffort, ttsEnabled, initialPrompt);
            team.addMember(member);
            return member;
        }
    }

    // A member of the team with the standard settings; nothing runs until its team gives it a turn.
    // The model and effort are the member's own, given by the caller, so each member can run a different one.
    private TeamMember newMember(Team team, TeamMember.TeamMemberName name, String title, String modelName, String modelEffort, boolean ttsEnabled, String initialPrompt) {
        // Made before the agent, since the system prompt tells the member its own ID
        String memberID = TeamMember.generateID();
        String systemPrompt = PromptGenerationUtil.buildInitialSystemPromptForNewTeamMembers(this.configuration, team, name, memberID);
        // Each named directory is passed to claude with --add-dir, so the member may work in it too
        List<String> additionalDirectories = new ArrayList<>();
        for (TeamNamedDirectory namedDirectory : team.getNamedDirectories()) {
            additionalDirectories.add(namedDirectory.getDirectory());
        }
        AgentInstance agentInstance = this.newAgentInstance(name.toString(), team.getWorkingDirectory(), additionalDirectories, modelName, modelEffort, systemPrompt);
        return new TeamMember(memberID, name, title, agentInstance, ttsEnabled, initialPrompt);
    }

    // The agent of a new member, with the standard settings; it works in its team's folder. The only place that decides which agent runs: Claude Code, for now the only one.
    private AgentInstance newAgentInstance(String label, String workingDirectory, List<String> additionalDirectories, String modelName, String modelEffort, String initialSystemPrompt) {
        // The token in the environment, which the curl calls read it from.
        // Set even when empty, so a variable of the same name that the server inherited is never used
        Map<String, String> environmentVariables = Map.of(PromptGenerationUtil.TOKEN_VARIABLE, this.configuration.getWebserverAuthenticationToken());
        return new ClaudeAgentInstance(
                this.logService,
                this.claudeProcessService,
                label,
                workingDirectory,
                modelName,
                modelEffort,
                this.configuration.getAgentMaxTurns(),
                this.configuration.getAgentMaxBudgetUSD(),
                this.claudeSettingsFilePath,
                initialSystemPrompt,
                additionalDirectories,
                environmentVariables
        );
    }

}
