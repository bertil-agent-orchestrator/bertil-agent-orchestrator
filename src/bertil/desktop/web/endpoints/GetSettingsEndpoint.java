package bertil.desktop.web.endpoints;

import bertil.desktop.configuration.Configuration;
import bertil.desktop.exceptions.BertilException;
import bertil.desktop.web.AbstractEndpoint;
import bertil.desktop.web.ConnectionData;
import bertil.desktop.web.ExchangeOutput;
import bertil.desktop.web.RequestData;

import java.util.LinkedHashMap;
import java.util.Map;

// "get-settings": settings of this server the front-end needs, such as the working directory and model it suggests for a new team or member; add more settings here as they are needed.
public class GetSettingsEndpoint extends AbstractEndpoint {

    private final Configuration configuration;

    // Takes the configuration, which holds the defaults the front-end prefills.
    public GetSettingsEndpoint(Configuration configuration) {
        this.configuration = configuration;
    }

    // Answers { "defaultWorkingDirectory": "C:\\...\\bertil_desktop", "defaultModelName": "haiku", "defaultModelEffort": "medium", "defaultMaxConcurrentTurns": 3, "ttsEngine": "browser" }: the project folder, which only the server knows, and the model and effort from the config files, which the front-end prefills when adding a member, how many members of a new team may take a turn at the same time, and what reads messages aloud.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("defaultWorkingDirectory", this.configuration.getDefaultWorkingDirectory());
        json.put("defaultModelName", this.configuration.getAgentModelName());
        json.put("defaultModelEffort", this.configuration.getAgentModelEffort());
        json.put("defaultMaxConcurrentTurns", this.configuration.getTeamMaxConcurrentTurns());
        json.put("ttsEngine", this.configuration.getTTSEngine());
        output.send200JSON(json);
    }

}
