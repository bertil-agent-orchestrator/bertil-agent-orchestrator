package bertil.orchestrator.team;

import bertil.orchestrator.cron.CronUtil;
import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.team.exceptions.BertilDuplicateTeamNameException;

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

    // Adds a team to the pool, so the pool can find it and delete it; a BertilDuplicateTeamNameException (a 400) when another team already has its name, ignoring case.
    // Synchronized with renameTeam, so two teams added or renamed at the same moment can't end up with the same name.
    public synchronized void addTeam(Team team) throws BertilDuplicateTeamNameException {
        this.checkNameIsFree(team.getName(), team);
        this.teams.add(team);
    }

    // Renames the team; a BertilDuplicateTeamNameException (a 400) when another team already has the name, ignoring case. Renaming a team to its own name, in any case, is allowed.
    // The only way to rename a team, so the check can't be skipped; synchronized with addTeam.
    public synchronized void renameTeam(Team team, Team.TeamName name) throws BertilDuplicateTeamNameException {
        this.checkNameIsFree(name, team);
        team.setName(name);
    }

    // Throws a BertilDuplicateTeamNameException when a team other than the given one (null for none) already has the name, ignoring case; names are trimmed by TeamName.
    // Also called by TeamService before it creates a team, so a refused name leaves no chat log behind; addTeam checks again under the lock.
    public synchronized void checkNameIsFree(Team.TeamName name, Team team) throws BertilDuplicateTeamNameException {
        Team other = this.getTeamByName(name.toString());
        if (other != null && other != team) {
            throw new BertilDuplicateTeamNameException("There is already a team called \"" + other.getName() + "\"; team names must be different, ignoring case.");
        }
    }

    // The team with the name, ignoring case and spaces around it, or null when there is none; names are unique, so there is at most one.
    public Team getTeamByName(String name) {
        for (Team team : this.teams) {
            if (team.getName().toString().equalsIgnoreCase(name.trim())) {
                return team;
            }
        }
        return null;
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
