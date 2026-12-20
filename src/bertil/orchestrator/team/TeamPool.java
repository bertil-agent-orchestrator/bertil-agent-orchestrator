package bertil.orchestrator.team;

import bertil.orchestrator.cron.CronUtil;
import bertil.orchestrator.exceptions.BertilBadRequestException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

// The manager of every team in Bertil Agent Orchestrator: keeps them in one list, triggers their cron jobs and ends them.
// Created once in Main, like the other services; teams are created elsewhere and added with addTeam().
public class TeamPool {

    // Every team, ended ones included, in the order they were added; CopyOnWriteArrayList, since teams may be added while other threads read the list
    private final List<Team> teams;

    // Creates an empty pool.
    public TeamPool() {
        this.teams = new CopyOnWriteArrayList<>();
    }

    // Adds a team to the pool, so the pool can find it and end it.
    public void addTeam(Team team) {
        this.teams.add(team);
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

    // Every team, ended ones included, in the order they were added; a copy, so callers can't change the pool's own list.
    public List<Team> getTeams() {
        return List.copyOf(this.teams);
    }

    // Loops over every team and its cron jobs, and gives each job whose pattern matches the time to its team as a CRON_JOB event, which gives the members a turn.
    // Meant to be called once a minute; ended teams and disabled jobs are skipped.
    public void triggerCronJobs(LocalDateTime time) {
        for (Team team : this.teams) {
            if (team.isEnded()) {
                continue;
            }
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

    // Ends every team that has not ended yet, killing any running prompt; used when Bertil Agent Orchestrator shuts down. Each team logs its own end.
    public void endAll() {
        for (Team team : this.teams) {
            team.end();
        }
    }

}
