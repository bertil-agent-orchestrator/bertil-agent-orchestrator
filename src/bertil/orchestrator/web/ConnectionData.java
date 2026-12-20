package bertil.orchestrator.web;

import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.utils.StringUtil;
import io.undertow.server.HttpServerExchange;

public class ConnectionData {

    private final RequestMethod requestMethod;
    private final String path;
    private final String clientRemoteAddress;

    // Reads the method, path and client address from the request; an unsupported method (such as PUT) throws a BertilBadRequestException.
    public ConnectionData(HttpServerExchange request) throws BertilException {
        this.requestMethod = RequestMethod.get(request.getRequestMethod().toString());
        this.path = request.getRelativePath();
        this.clientRemoteAddress = initClientRemoteAddress(request);
    }

    // Uses the first X-Forwarded-For address when behind a proxy, otherwise the socket address.
    private String initClientRemoteAddress(HttpServerExchange exchange) {
        String forwarded = exchange.getRequestHeaders().getFirst("X-Forwarded-For");
        if (!StringUtil.isEmpty(forwarded)) {
            return forwarded.split(",")[0].trim();
        }
        return exchange.getSourceAddress().getAddress().getHostAddress();
    }

    // The client's IP address; taken from X-Forwarded-For, which a client can fake, so only use it for logging.
    public String getClientRemoteAddress() {
        return this.clientRemoteAddress;
    }

    // The URL-decoded request path without the query string, such as "/uptime".
    public String getPath() {
        return this.path;
    }

    // The HTTP method of the request.
    public RequestMethod getRequestMethod() {
        return this.requestMethod;
    }

}
