package bertil.orchestrator.web.endpoints;

import bertil.orchestrator.configuration.Configuration;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.web.AbstractEndpoint;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

import java.util.LinkedHashMap;
import java.util.Map;

// "get-settings": settings of this server the front-end needs, such as the working directory and model it suggests for a new team or member; add more settings here as they are needed.
public class GetSettingsEndpoint extends AbstractEndpoint {

    private final Configuration configuration;

    // Takes the configuration, which holds the defaults the front-end prefills.
    public GetSettingsEndpoint(Configuration configuration) {
        this.configuration = configuration;
    }

    // Answers { "defaultWorkingDirectory": "C:\\...\\bertil_agent_orchestrator", "defaultMaxConcurrentWorkers": 3, "ttsEngine": "browser", "userName": "Christoffer" }: the project folder, which only the server knows,
    // how many members of a new team may work at the same time, what reads messages aloud, and the user's name, which the pages send their user messages as.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("defaultWorkingDirectory", this.configuration.getDefaultWorkingDirectory());
        json.put("defaultMaxConcurrentWorkers", this.configuration.getTeamMaxConcurrentWorkers());
        json.put("ttsEngine", this.configuration.getTTSEngine());
        json.put("userName", this.configuration.getUserName());
        output.send200JSON(json);
    }

}
