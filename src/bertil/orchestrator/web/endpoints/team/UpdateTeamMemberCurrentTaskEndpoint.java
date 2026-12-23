package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.team.TeamMember;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

// "update-team-member-current-task": how a member reports what it is working on, or clears it. It adds an event that agents are never told about and that gives nobody a turn; work is given out in the discussion.
public class UpdateTeamMemberCurrentTaskEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public UpdateTeamMemberCurrentTaskEndpoint(TeamPool pool) {
        super(pool);
    }

    // Takes the JSON body { "teamID", "memberID", "currentTask" }, such as "Reviewing WebServerService for security issues", or "" to clear it, and answers the member.
    // A 400 when currentTask is missing or when the team or member doesn't exist.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");
        String memberID = requestData.getPostData("memberID", "The member ID is missing.");
        // "" is a value here (no task), but a missing one is refused, so a misspelled key can't clear the task
        String currentTask = requestData.getPostDataOrBlank("currentTask", "\"currentTask\" is missing; send \"\" to clear the task.");

        Team team = this.findTeam(teamID);

        TeamMember member = team.getMember(memberID);
        if (member == null) {
            throw new BertilBadRequestException("Team \"" + team.getName() + "\" has no member with the ID \"" + memberID + "\".");
        }

        team.setMemberCurrentTask(member, currentTask);

        output.send200JSON(toJSON(member));

    }

}
