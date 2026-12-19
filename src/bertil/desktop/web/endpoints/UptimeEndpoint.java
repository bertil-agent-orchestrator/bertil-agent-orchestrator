package bertil.desktop.web.endpoints;

import bertil.desktop.exceptions.BackendException;
import bertil.desktop.web.AbstractEndpoint;
import bertil.desktop.web.ConnectionData;
import bertil.desktop.web.ExchangeOutput;
import bertil.desktop.web.RequestData;

public class UptimeEndpoint extends AbstractEndpoint {

    // Answers "ok", so monitoring can check that the server is up.
    @Override
    public void perform(ConnectionData connectionData, RequestData requestData, ExchangeOutput output) throws BackendException {

        output.send200String("ok");

    }

}
