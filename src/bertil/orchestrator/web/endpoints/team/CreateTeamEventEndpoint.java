package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.team.TeamEvent;
import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

// "create-team-event": adds an event of the given type to a team's discussion, which every member gets on its next turn: a message from a person the team works for (USER_MESSAGE),
// such as the user writing on the team page, or something from a script or feed (EXTERNAL_EVENT). The other event types come from the server itself, so they can't be created here.
public class CreateTeamEventEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public CreateTeamEventEndpoint(TeamPool pool) {
        super(pool);
    }

    // Takes the JSON body { "teamID", "type", "author", "text" } and answers the team's summary. All four are required; a missing value gives a 400.
    // type "USER_MESSAGE": author is the person's name, such as "Christoffer"; it answers what the team needed the user for, gives the members new turns and resumes a paused team.
    // type "EXTERNAL_EVENT": author is the script or feed, such as "Game feed", 3 to 128 characters; one that ends with "(User)" gives a 400, so it can't pass itself off as a person.
    // Any other type, or a name or text that is too long, gives a 400.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");
        String type = requestData.getPostData("type", "The type is missing: send \"USER_MESSAGE\" for a person or \"EXTERNAL_EVENT\" for a script or feed.");
        String author = requestData.getPostData("author", "The author is missing.");
        TeamEvent.EventText text = new TeamEvent.EventText(requestData.getPostData("text", "The text is missing."));

        // The text's own limit is checked by its type; a text that is too long is a BertilIllegalArgumentException, which is a 400
        text.validate();

        Team team = this.findTeam(teamID);

        if (type.equals(TeamEvent.Type.USER_MESSAGE.name())) {
            // A person's name has its own limits, checked by its type
            TeamEvent.UserName userName = new TeamEvent.UserName(author);
            userName.validate();
            team.addUserMessage(userName, text);
        } else if (type.equals(TeamEvent.Type.EXTERNAL_EVENT.name())) {
            // The source has its own limits, checked by its type
            TeamEvent.EventSource source = new TeamEvent.EventSource(author);
            source.validate();
            // The members are told that only messages marked (User) are from the people they work for, so no outside source may look like one
            if (author.trim().toLowerCase().endsWith("(user)")) {
                throw new BertilBadRequestException("The author \"" + author + "\" of an EXTERNAL_EVENT can't end with \"(User)\": a person the team works for writes a USER_MESSAGE.");
            }
            team.addExternalEvent(source, text);
        } else {
            throw new BertilBadRequestException("The type must be \"USER_MESSAGE\" or \"EXTERNAL_EVENT\", not \"" + type + "\".");
        }

        output.send200JSON(toSummaryJSON(team));

    }

}
