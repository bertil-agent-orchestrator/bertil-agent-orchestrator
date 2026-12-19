package bertil.desktop.web.endpoints.team;

import bertil.desktop.team.TeamPool;
import bertil.desktop.team.Team;
import bertil.desktop.team.TeamCronJob;
import bertil.desktop.team.TeamEvent;
import bertil.desktop.team.TeamMember;
import bertil.desktop.exceptions.BadRequestException;
import bertil.desktop.utils.DateUtil;
import bertil.desktop.web.AbstractEndpoint;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// The base for the team endpoints: finds a team by ID and turns teams, members and events into JSON.
// The JSON is built as maps rather than by serializing the objects themselves, since those hold things that must not reach the browser
// (such as the member's Claude instance) and Gson can't read java.time classes on Java 17.
public abstract class AbstractTeamEndpoint extends AbstractEndpoint {

    protected final TeamPool pool;

    // Takes the pool every team lives in.
    protected AbstractTeamEndpoint(TeamPool pool) {
        this.pool = pool;
    }

    // The team with the ID, or a 400 when there is none, so a wrong or old ID is the client's error.
    protected Team findTeam(String teamID) throws BadRequestException {
        Team team = this.pool.getTeam(teamID);
        if (team == null) {
            throw new BadRequestException("There is no team with the ID \"" + teamID + "\".");
        }
        return team;
    }

    // What get-all-teams shows of a team: who it is, the folder its members work in, what it is doing and what it has cost, without members or events.
    protected static Map<String, Object> toSummaryJSON(Team team) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", team.getID());
        json.put("label", team.getLabel());
        json.put("workingDirectory", team.getWorkingDirectory());
        json.put("status", team.getStatus());
        json.put("ended", team.isEnded());
        json.put("maxTurns", team.getMaxTurns());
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

    // A cron job: its pattern, such as "0 * * * *", and the prompt the team gets when it runs.
    private static Map<String, Object> toJSON(TeamCronJob cronJob) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("pattern", cronJob.getCronPattern().getPattern());
        json.put("prompt", cronJob.getPrompt());
        return json;
    }

    // A member: who it is and what its title is, whether it is on call, what it is doing right now, its current task, the model and effort it runs with, its initial prompt and what it has cost; where it works is on the team.
    // The status is "IDLE", "WORKING" or "KILLED"; it and the activity are read one after the other, so a prompt that ends in between can give "WORKING" with an empty activity.
    protected static Map<String, Object> toJSON(TeamMember member) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", member.getID());
        json.put("name", member.getName());
        json.put("title", member.getTitle());
        json.put("onCall", member.isOnCall());
        json.put("status", member.getStatus().name());
        json.put("currentActivity", member.getCurrentActivity());
        json.put("currentTask", member.getCurrentTask());
        json.put("modelName", member.getModelName());
        json.put("modelEffort", member.getModelEffort());
        json.put("initialPrompt", member.getInitialPrompt());
        json.put("totalCostUSD", member.getTotalCostUSD());
        json.put("totalTurns", member.getTotalTurns());
        return json;
    }

    // An event with its ID; "author" is the member's name for a member's message, the source for an external event, "Setting" for the initial team prompt, and null for a task or on call update.
    private static Map<String, Object> toJSON(TeamEvent event) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", event.getID());
        json.put("type", event.getType().name());
        json.put("time", DateUtil.toISO8601UTC(event.getTime()));
        if (event.getAuthor() != null) {
            json.put("author", event.getAuthor().getName());
        } else {
            json.put("author", event.getSource());
        }
        json.put("text", event.getText());
        json.put("shouldBeActedOn", event.shouldBeActedOn());
        return json;
    }

}
