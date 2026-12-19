package bertil.desktop.web.endpoints.team;

import bertil.desktop.team.TeamPool;
import bertil.desktop.team.Team;
import bertil.desktop.team.TeamMember;
import bertil.desktop.exceptions.BertilException;
import bertil.desktop.exceptions.BadRequestException;
import bertil.desktop.web.ConnectionData;
import bertil.desktop.web.ExchangeOutput;
import bertil.desktop.web.RequestData;

// "update-team-member-current-task": gives a member a task, replaces the one it has, or clears it, which adds a "task updated" event. A new task gives the member a turn.
public class UpdateTeamMemberCurrentTaskEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public UpdateTeamMemberCurrentTaskEndpoint(TeamPool pool) {
        super(pool);
    }

    // Takes the JSON body { "teamID", "memberID", "currentTask" }, such as "Review WebServerService for security issues", or "" to clear the task, and answers the member.
    // A 400 when currentTask is missing, when the member already has that task, when the team or member doesn't exist, or when the team has ended.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");
        String memberID = requestData.getPostData("memberID", "The member ID is missing.");
        // "" is a value here (no task), but a missing one is refused, so a misspelled key can't clear the task
        String currentTask = requestData.getPostDataOrBlank("currentTask", "\"currentTask\" is missing; send \"\" to clear the task.");

        Team team = this.findTeam(teamID);

        // An ended team takes no more turns, so a task in it would never be done
        if (team.isEnded()) {
            throw new BadRequestException("Team \"" + team.getLabel() + "\" has ended, so the member was not updated.");
        }

        TeamMember member = team.getMember(memberID);
        if (member == null) {
            throw new BadRequestException("Team \"" + team.getLabel() + "\" has no member with the ID \"" + memberID + "\".");
        }

        team.setMemberCurrentTask(member, currentTask);

        output.send200JSON(toJSON(member));

    }

}
