package bertil.desktop.web;

import bertil.desktop.exceptions.BertilException;

// The base for every endpoint; endpoints are registered by method name in EndpointsService.
public abstract class AbstractEndpoint {

    // Handles one request and must send exactly one response through the output, or WebServerService reports an error.
    public abstract void perform(
            ConnectionData connectionData,
            RequestData requestData,
            ExchangeOutput output
    ) throws BertilException;

}
