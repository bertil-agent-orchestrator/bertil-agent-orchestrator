package bertil.orchestrator.web.endpoints.team;

import bertil.orchestrator.team.TeamPool;
import bertil.orchestrator.team.Team;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

// "update-team-current-task": how a member, usually the leader, reports what the whole team is working on and how far it has come, or clears it. Only shown on the web pages: it adds no event and gives nobody a turn.
public class UpdateTeamCurrentTaskEndpoint extends AbstractTeamEndpoint {

    // Takes the pool every team lives in.
    public UpdateTeamCurrentTaskEndpoint(TeamPool pool) {
        super(pool);
    }

    // Takes the JSON body { "teamID", "currentTask" }, such as "Reviewing version 9, 2 of 3 parts done", or "" to clear it, and answers the team's summary.
    // A 400 when currentTask is missing or when the team doesn't exist.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        String teamID = requestData.getPostData("teamID", "The team ID is missing.");
        // "" is a value here (no task), but a missing one is refused, so a misspelled key can't clear the task
        String currentTask = requestData.getPostDataOrBlank("currentTask", "\"currentTask\" is missing; send \"\" to clear the task.");

        Team team = this.findTeam(teamID);


        team.setCurrentTask(currentTask);

        output.send200JSON(toSummaryJSON(team));

    }

}
