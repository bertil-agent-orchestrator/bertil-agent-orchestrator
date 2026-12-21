package bertil.orchestrator.team;

import bertil.orchestrator.cron.CronUtil;
import bertil.orchestrator.exceptions.BertilBadRequestException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

// The manager of every team in Bertil Agent Orchestrator: keeps them in one list, triggers their cron jobs and deletes them.
// Created once in Main, like the other services; teams are created elsewhere and added with addTeam().
public class TeamPool {

    // Every team, in the order they were added; CopyOnWriteArrayList, since teams may be added while other threads read the list
    private final List<Team> teams;

    // Creates an empty pool.
    public TeamPool() {
        this.teams = new CopyOnWriteArrayList<>();
    }

    // Adds a team to the pool, so the pool can find it and end it.
    public void addTeam(Team team) {
        this.teams.add(team);
    }

    // Deletes the team: deletes every member first (killing its claude process and its thread), so nothing of it keeps running unseen, then removes it from the pool,
    // so it is no longer found or listed and its cron jobs never run again. Its log files in logs/teams/<teamID>/ stay.
    public void deleteTeam(Team team) {
        team.deleteAllMembers();
        this.teams.remove(team);
    }

    // The team with the ID, or null when there is none.
    public Team getTeam(String id) {
        for (Team team : this.teams) {
            if (team.getID().equals(id)) {
                return team;
            }
        }
        return null;
    }

    // Every team, in the order they were added; a copy, so callers can't change the pool's own list.
    public List<Team> getTeams() {
        return List.copyOf(this.teams);
    }

    // Loops over every team and its cron jobs, and gives each job whose pattern matches the time to its team as a CRON_JOB event, which gives the members a turn.
    // Meant to be called once a minute; disabled jobs are skipped, and a deleted team is no longer in the pool.
    public void triggerCronJobs(LocalDateTime time) {
        for (Team team : this.teams) {
            for (TeamCronJob cronJob : team.getCronJobs()) {
                if (!cronJob.isEnabled()) {
                    continue;
                }
                // Every pattern was checked when its job was created, so a failure here is a bug, not bad input
                try {
                    if (CronUtil.matches(cronJob.getCronPattern(), time)) {
                        team.addCronJobEvent(cronJob);
                    }
                } catch (BertilBadRequestException exception) {
                    throw new IllegalStateException("The cron job's pattern was checked when it was created, but is invalid now.", exception);
                }
            }
        }
    }

    // Deletes every team, killing every member's agent and thread; used when Bertil Agent Orchestrator shuts down, since teams only live in memory anyway.
    public void deleteAllTeams() {
        for (Team team : this.teams) {
            this.deleteTeam(team);
        }
    }

}
