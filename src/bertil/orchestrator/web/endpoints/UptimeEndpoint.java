package bertil.orchestrator.web.endpoints;

import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.web.AbstractEndpoint;
import bertil.orchestrator.web.ConnectionData;
import bertil.orchestrator.web.ExchangeOutput;
import bertil.orchestrator.web.RequestData;

public class UptimeEndpoint extends AbstractEndpoint {

    // Answers "ok", so monitoring can check that the server is up.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BertilException {

        output.send200String("ok");

    }

}
