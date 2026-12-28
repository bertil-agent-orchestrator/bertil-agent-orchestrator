package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.team.*;
import bertil.orchestrator.utils.DateUtil;
import bertil.orchestrator.web.AbstractEndpoint;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// The base for the team endpoints: finds a team by ID and turns teams, members and events into JSON.
// The JSON is built as maps rather than by serializing the objects themselves, since those hold things that must not reach the browser
// (such as the member's agent instance) and Gson can't read java.time classes on Java 17.
public abstract class AbstractTeamEndpoint extends AbstractEndpoint {

    protected final TeamPool pool;

    // Takes the pool every team lives in.
    protected AbstractTeamEndpoint(TeamPool pool) {
        this.pool = pool;
    }

    // The team with the ID, or a 400 when there is none, so a wrong or old ID is the client's error.
    protected Team findTeam(String teamID) throws BertilBadRequestException {
        Team team = this.pool.getTeam(teamID);
        if (team == null) {
            throw new BertilBadRequestException("There is no team with the ID \"" + teamID + "\".");
        }
        return team;
    }

    // What get-all-teams shows of a team: who it is, the folder its members work in, what it is doing and what it has cost, without members or events.
    protected static Map<String, Object> toSummaryJSON(Team team) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", team.getID());
        json.put("name", team.getName().toString());
        json.put("workingDirectory", team.getWorkingDirectory());
        // Written by hand like the rest, since the domain objects are never serialized
        List<Map<String, Object>> namedDirectories = new ArrayList<>();
        for (TeamNamedDirectory namedDirectory : team.getNamedDirectories()) {
            Map<String, Object> namedDirectoryJSON = new LinkedHashMap<>();
            namedDirectoryJSON.put("name", namedDirectory.getName());
            namedDirectoryJSON.put("directory", namedDirectory.getDirectory());
            namedDirectoryJSON.put("description", namedDirectory.getDescription());
            namedDirectories.add(namedDirectoryJSON);
        }
        json.put("namedDirectories", namedDirectories);
        json.put("status", team.getStatus());
        json.put("currentTask", team.getCurrentTask());
        json.put("needsUser", team.getNeedsUser());
        json.put("maxTurns", team.getMaxTurns());
        json.put("maxConcurrentWorkers", team.getMaxConcurrentWorkers());
        json.put("memberCount", team.getMembers().size());
        json.put("eventCount", team.getEvents().size());
        json.put("totalCostUSD", team.getTotalCost());
        json.put("totalTurns", team.getTotalTurns());
        return json;
    }

    // A whole team: the summary, plus the initial team prompt, every member and every event.
    protected static Map<String, Object> toFullJSON(Team team) {
        Map<String, Object> json = toSummaryJSON(team);
        json.put("initialTeamPrompt", team.getInitialTeamPrompt());

        // Members in turn order
        List<Map<String, Object>> members = new ArrayList<>();
        for (TeamMember member : team.getMembers()) {
            members.add(toJSON(member));
        }
        json.put("members", members);

        // Events in the order they happened
        List<Map<String, Object>> events = new ArrayList<>();
        for (TeamEvent event : team.getEvents()) {
            events.add(toJSON(event));
        }
        json.put("events", events);

        // Cron jobs in the order they were added
        List<Map<String, Object>> cronJobs = new ArrayList<>();
        for (TeamCronJob cronJob : team.getCronJobs()) {
            cronJobs.add(toJSON(cronJob));
        }
        json.put("cronJobs", cronJobs);

        return json;
    }

    // A cron job: its ID, its name, its pattern, such as "0 * * * *", the prompt the team gets when it runs, whether it is enabled, and when it last ran ("" when it has not run yet, so it is never null).
    protected static Map<String, Object> toJSON(TeamCronJob cronJob) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", cronJob.getID());
        json.put("name", cronJob.getName());
        json.put("pattern", cronJob.getCronPattern().getPattern());
        json.put("prompt", cronJob.getPrompt());
        json.put("enabled", cronJob.isEnabled());
        // Read once, since the cron thread may set it in between
        LocalDateTime lastRun = cronJob.getLastRun();
        json.put("lastRun", lastRun == null ? "" : DateUtil.toISO8601UTC(lastRun));
        return json;
    }

    // A member: who it is and what its title is, whether it is on call, the technical step it is on right now, what it says it is working on, the model and effort it runs with, its agent's session ID ("" before its first answer), its initial prompt and what it has cost; where it works is on the team.
    // The status is "IDLE", "WAITING", "RESTING", "WORKING" or "KILLED"; it and the activity are read one after the other, so a prompt that ends in between can give "WORKING" with an empty activity.
    protected static Map<String, Object> toJSON(TeamMember member) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", member.getID());
        json.put("name", member.getName().toString());
        json.put("title", member.getTitle());
        json.put("onCall", member.isOnCall());
        // Read once, so the status and the seconds belong together
        TeamMemberStatus status = member.getStatus();
        json.put("status", status.name());
        json.put("restingSecondsLeft", status == TeamMemberStatus.RESTING ? member.getRestingSecondsLeft() : 0);
        json.put("currentTechnicalActivity", member.getCurrentTechnicalActivity());
        json.put("currentTask", member.getCurrentTask());
        // "" rather than null when no turn has ended yet, like a cron job's lastRun
        LocalDateTime lastTurnEnded = member.getLastTurnEnded();
        json.put("lastTurnEnded", lastTurnEnded == null ? "" : DateUtil.toISO8601UTC(lastTurnEnded));
        json.put("modelName", member.getModelName());
        json.put("modelEffort", member.getModelEffort());
        json.put("ttsEnabled", member.isTTSEnabled());
        json.put("agentInstanceSessionID", member.getAgentInstanceSessionID());
        // The next prompt its agent predicts the user will write; "" for none, never null (the agent's contract)
        json.put("promptSuggestion", member.getPromptSuggestion());
        json.put("initialPrompt", member.getInitialPrompt());
        json.put("totalCostUSD", member.getTotalCostUSD());
        json.put("totalTurns", member.getTotalTurns());
        return json;
    }

    // An event with its ID; "author" is the member's name for a member's message, join or failed run, else the source ("Setting" for the initial team prompt, the script or feed, the person who wrote, or "Cron job"), and null for on call and cron job enabled updates.
    private static Map<String, Object> toJSON(TeamEvent event) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", event.getID().toString());
        json.put("type", event.getType().name());
        json.put("time", DateUtil.toISO8601UTC(event.getTime()));
        if (event.getAuthor() != null) {
            json.put("author", event.getAuthor().getName().toString());
        } else {
            json.put("author", event.getSource() == null ? null : event.getSource().toString());
        }
        json.put("text", event.getText().toString());
        json.put("shouldBeActedOn", event.shouldBeActedOn());
        json.put("visibleForAgents", event.isVisibleForAgents());
        return json;
    }

}
