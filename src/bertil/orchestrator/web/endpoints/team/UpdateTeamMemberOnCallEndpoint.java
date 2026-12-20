package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.team.TeamMember;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

// "update-team-member-on-call": puts a member on call or takes it off call; one that is off call gets no turns until it is put on call again.
public class UpdateTeamMemberOnCallEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public UpdateTeamMemberOnCallEndpoint(TeamPool pool) {
        super(pool);
    }

    // Takes the JSON body { "teamID", "memberID", "onCall": "true" or "false" } and answers the member.
    // A 400 when the member already has that value, when the team or member doesn't exist, or when the team has ended.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");
        String memberID = requestData.getPostData("memberID", "The member ID is missing.");
        boolean onCall = requestData.getPostDataAsBoolean("onCall", "\"onCall\" is missing.");

        Team team = this.findTeam(teamID);

        // An ended team takes no more turns, so putting a member in it on call or off call would mean nothing
        if (team.isEnded()) {
            throw new BertilBadRequestException("Team \"" + team.getLabel() + "\" has ended, so the member was not updated.");
        }

        TeamMember member = team.getMember(memberID);
        if (member == null) {
            throw new BertilBadRequestException("Team \"" + team.getLabel() + "\" has no member with the ID \"" + memberID + "\".");
        }

        team.setMemberOnCall(member, onCall);

        output.send200JSON(toJSON(member));

    }

}
