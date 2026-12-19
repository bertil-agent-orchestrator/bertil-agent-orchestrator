package bertil.desktop.web.endpoints;

import bertil.desktop.exceptions.BackendException;
import bertil.desktop.team.TeamService;
import bertil.desktop.web.AbstractEndpoint;
import bertil.desktop.web.ConnectionData;
import bertil.desktop.web.ExchangeOutput;
import bertil.desktop.web.RequestData;

import java.util.LinkedHashMap;
import java.util.Map;

// "get-settings": settings of this server the front-end needs, such as the working directory it suggests for a new team; add more settings here as they are needed.
public class GetSettingsEndpoint extends AbstractEndpoint {

    private final TeamService teamService;

    // Takes the service that knows the default working directory.
    public GetSettingsEndpoint(TeamService teamService) {
        this.teamService = teamService;
    }

    // Answers { "defaultWorkingDirectory": "C:\\...\\bertil_desktop" }: the project folder, which only the server knows, since it is the folder the server runs from.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BackendException {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("defaultWorkingDirectory", this.teamService.getDefaultWorkingDirectory());
        output.send200JSON(json);
    }

}
