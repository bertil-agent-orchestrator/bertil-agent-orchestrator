package bertil.desktop.web.endpoints.team;

import bertil.desktop.exceptions.BertilBadRequestException;
import bertil.desktop.exceptions.BertilException;
import bertil.desktop.team.Team;
import bertil.desktop.team.TeamMember;
import bertil.desktop.team.TeamPool;
import bertil.desktop.web.ConnectionData;
import bertil.desktop.web.ExchangeOutput;
import bertil.desktop.web.RequestData;

// "update-team-member-on-call": puts a member on call or takes it off call; one that is off call is skipped in the round robin until it is put on call again.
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
