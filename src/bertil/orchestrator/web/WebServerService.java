package bertil.orchestrator.web;

import bertil.orchestrator.configuration.Configuration;
import bertil.orchestrator.exceptions.BertilBadRequestException;
import bertil.orchestrator.exceptions.BertilException;
import bertil.orchestrator.exceptions.BertilUnauthorizedException;
import bertil.orchestrator.log.LogService;
import bertil.orchestrator.utils.FileUtil;
import bertil.orchestrator.utils.NetworkUtil;
import bertil.orchestrator.utils.StringUtil;
import bertil.orchestrator.utils.UUIDUtil;
import io.undertow.Undertow;
import io.undertow.UndertowOptions;
import io.undertow.server.HttpHandler;
import io.undertow.server.HttpServerExchange;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Locale;

public class WebServerService implements HttpHandler {

    // Where the dashboard's pages are, in public/dashboard/; the rest of public/ is for everything else, such as the favicon
    public static final String DASHBOARD_PATH = "/dashboard/";

    private final Configuration configuration;
    private final LogService logService;
    private final EndpointsService endpointsService;
    private final StaticFileService staticFileService;

    // Keeps the services it routes requests to; nothing runs until start() is called.
    public WebServerService(
            Configuration configuration,
            LogService logService,
            EndpointsService endpointsService,
            StaticFileService staticFileService
    ) {
        this.configuration = configuration;
        this.logService = logService;
        this.endpointsService = endpointsService;
        this.staticFileService = staticFileService;
    }

    // The dashboard's full address on this machine, such as "http://localhost:8085/dashboard/", for everything that opens it or tells the user where it is.
    public static String getDashboardURL(Configuration configuration) {
        return "http://localhost:" + configuration.getWebserverPort() + DASHBOARD_PATH;
    }

    // Starts Undertow on 127.0.0.1 and the configured bind IP with this class as the request handler; throws when it can't listen there.
    public void start() throws BertilException {

        // Undertow defaults to 2 MB, which is too small for large post bodies
        long maxRequestEntitySizeInBytes = 20L * 1024 * 1024;

        // Always reachable on 127.0.0.1 (this machine), so the members and the dashboard here work whatever the bind IP is
        String bindIP = this.configuration.getWebserverBindIP();
        int port = this.configuration.getWebserverPort();
        Undertow.Builder builder = Undertow.builder()
                .setServerOption(UndertowOptions.MAX_ENTITY_SIZE, maxRequestEntitySizeInBytes)
                .setHandler(this);

        // 0.0.0.0 already covers 127.0.0.1; any other address is a listener of its own. Only this opens the server to others,
        // who can then run commands on this machine, since the server starts Claude agents with the user's own login
        if (!bindIP.equals("0.0.0.0")) {
            builder.addHttpListener(port, "127.0.0.1");
        }
        if (!bindIP.equals("127.0.0.1")) {
            builder.addHttpListener(port, bindIP);
        }

        Undertow server = builder.build();
        try {
            server.start();
        } catch (RuntimeException exception) {
            // Undertow wraps the network error, such as a port in use or an IP this machine doesn't have
            throw new BertilException("Could not start the web server on port " + port + " with the bind IP \"" + bindIP + "\": " + exception.getMessage());
        }

        // Without a token, everyone who can reach a network address can run agents on this machine
        if (!bindIP.startsWith("127.") && this.configuration.getWebserverAuthenticationToken().isEmpty()) {
            this.logService.warning(WebServerService.class, "The server listens on \"" + bindIP + "\" without an authentication token, so anyone on the network can use it. Set BERTIL_WEBSERVER_AUTHENTICATION_TOKEN in " + this.configuration.getTokenFile() + ".");
        }

        this.logService.info(WebServerService.class, "Web server is now running on port \"" + port + "\", on 127.0.0.1 and the bind IP \"" + bindIP + "\".");
    }

    // Routes a request: the endpoint named by the "method" query parameter if there is one, otherwise a static file from the public folder, otherwise 404.
    @Override
    public void handleRequest(HttpServerExchange httpServerExchange) {

        // Blocking I/O is not allowed on the I/O thread, so reschedule on a worker thread first
        if (httpServerExchange.isInIoThread()) {
            httpServerExchange.dispatch(this);
            return;
        }

        // Required to do input and output streams
        httpServerExchange.startBlocking();

        // Browsers send the Origin header on cross-origin requests; a missing or "null" origin means no CORS headers are needed
        String requestOrigin = httpServerExchange.getRequestHeaders().getFirst("Origin");
        if ("null".equals(requestOrigin) || StringUtil.isEmpty(requestOrigin)) {
            requestOrigin = null;
        }

        ExchangeOutput exchangeOutput;
        try {
            exchangeOutput = new ExchangeOutput(
                    configuration,
                    requestOrigin,
                    httpServerExchange
            );
        } catch (Exception exception) {
            this.logService.exception(exception);
            return;
        }

        try {

            ConnectionData connectionData = new ConnectionData(httpServerExchange);

            // Against DNS rebinding: a web page whose own domain has been pointed at 127.0.0.1 counts as same-origin to the browser, but its requests still carry its own domain in Host
            String host = httpServerExchange.getRequestHeaders().getFirst("Host");
            if (!this.isAllowedHost(host)) {
                throw new BertilBadRequestException("Unknown host \"" + host + "\"; open the dashboard at " + getDashboardURL(this.configuration) + ".");
            }

            // If it is OPTIONS, it is a CORS check
            if (connectionData.getRequestMethod() == RequestMethod.OPTIONS) {
                exchangeOutput.send200String("ok");
                return;
            }

            if (this.handleEndpoint(connectionData, httpServerExchange, exchangeOutput)) {
                return;
            }

            if (this.handleStaticFile(connectionData, exchangeOutput)) {
                return;
            }

            if (this.handleDashboardRedirect(connectionData, exchangeOutput)) {
                return;
            }

            this.logService.warning(WebServerService.class, "Not found: " + connectionData.getRequestMethod() + " \"" + connectionData.getPath() + "\" from \"" + connectionData.getClientRemoteAddress() + "\".");
            exchangeOutput.send404NotFound("Not found.");

        } catch (BertilBadRequestException exception) {
            // The caller's mistake, so it gets the real message and nothing is logged
            exchangeOutput.sendBadRequest(exception.getMessage());
        } catch (BertilUnauthorizedException exception) {
            // A caller without the token gets the message and a 401; only the source address is logged, never the header
            this.logService.warning(WebServerService.class, "Refused a request without the right token from \"" + httpServerExchange.getSourceAddress().getAddress().getHostAddress() + "\" for \"" + httpServerExchange.getRelativePath() + "\".");
            exchangeOutput.send401Unauthorized(exception.getMessage());
        } catch (ExchangeOutput.IOExceptionWhileSendingToClient exception) {
            // The client went away before the response was written (closed tab, aborted request, etc.).
            // That is not a server error, so do not report it, and do not try to send anything back on a dead connection.
            this.logService.warning(WebServerService.class, "Client disconnected before the response could be sent: " + exception.getMessage());
        } catch (BertilException exception) {
            // A failure on the server's side, such as an unreadable file: logged with the request it came from, and the client gets only a general message
            exception.addMetadata("sourceAddress", httpServerExchange.getSourceAddress().toString());
            exception.addMetadata("requestMethod", httpServerExchange.getRequestMethod().toString());
            exception.addMetadata("requestPath", httpServerExchange.getRelativePath());
            exception.addMetadata("requestQueryString", httpServerExchange.getQueryString());
            exception.addMetadata("hostName", httpServerExchange.getHostName());
            exception.addMetadata("userAgent", httpServerExchange.getRequestHeaders().getFirst("User-Agent"));
            this.logService.exception(exception);
            exchangeOutput.send500InternalError("Unexpected error. Please inform server administrator.");
        } catch (Throwable exception) {
            // These Undertow errors are caused by the client (a dropped connection or a too large body), so they get a 400 instead of a 500
            String[] knownErrors = new String[]{
                    "UT000128: Remote peer closed connection before all data could be read",
                    "UT000020: Connection terminated as request was larger than",
            };
            for (String s : knownErrors) {
                if (exception.getMessage() != null && exception.getMessage().contains(s)) {
                    this.logService.exception(exception);
                    exchangeOutput.sendBadRequest(exception.getMessage());
                    return;
                }
            }
            this.logService.exception(exception);
            exchangeOutput.send500InternalError("Critical error.");
        }

    }

    // Runs the endpoint named by the "method" query parameter; returns false when there is no "method", so the request is a static file instead.
    // An endpoint call must be a POST; its data comes as query parameters and/or a JSON object body, never as a form post.
    private boolean handleEndpoint(ConnectionData connectionData, HttpServerExchange httpServerExchange, ExchangeOutput exchangeOutput) throws Exception {

        // No "method" means this is not an endpoint call; the path is then looked up as a static file
        if (!httpServerExchange.getQueryParameters().containsKey("method")) {
            return false;
        }

        // Endpoints only take POST requests, so every call, reading or changing, works the same way
        if (connectionData.getRequestMethod() != RequestMethod.POST) {
            throw new BertilBadRequestException("Endpoints only accept POST requests.");
        }

        // Against cross-site requests: any web page the user visits can make the browser POST here (a form, or fetch with "no-cors"), and members can run any command.
        // Browsers always send Origin on a cross-origin POST ("null" from a sandboxed frame or a file), so only this server's own pages and the configured origin get through;
        // curl and other programs send no Origin and are let through, since they already run on this machine
        String origin = httpServerExchange.getRequestHeaders().getFirst("Origin");
        if (origin != null && !this.isAllowedOrigin(origin, httpServerExchange.getRequestHeaders().getFirst("Host"))) {
            throw new BertilBadRequestException("Requests from \"" + origin + "\" are not allowed.");
        }

        // Checked before the body is read, so a caller without the token can't make the server take in a large body
        this.checkToken(httpServerExchange);

        String postString = new String(httpServerExchange.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        // The data comes as query parameters and/or a JSON body; form posts (multipart or URL-encoded) are refused, so a body is always JSON
        String contentType = httpServerExchange.getRequestHeaders().getFirst("Content-Type");
        boolean isJSON = contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("application/json");
        if (!postString.isBlank() && !isJSON) {
            throw new BertilBadRequestException("Endpoints only accept a JSON body (Content-Type: application/json) or query parameters, not form posts.");
        }

        RequestData requestData = new RequestData(httpServerExchange.getQueryParameters(), postString);

        String method = requestData.getQueryParameter("method", "Method is missing");

        String requestID = requestData.getQueryParameter("rid", "Request ID is missing.");
        if (!UUIDUtil.valid(requestID)) {
            throw new BertilBadRequestException("Request ID \"" + requestID + "\" is invalid.");
        }

        this.logService.info(WebServerService.class, "Got endpoint method \"" + method + "\" from \"" + connectionData.getClientRemoteAddress() + "\".");

        AbstractEndpoint endpoint = endpointsService.getByMethod(method);
        if (endpoint == null) {
            throw new BertilBadRequestException("Unknown method \"" + method + "\".");
        }

        endpoint.perform(
                connectionData,
                requestData,
                exchangeOutput
        );

        // A mistake in the endpoint's code, not an expected failure, so it is an unchecked exception, which gives a 500
        if (!exchangeOutput.isOutputSent()) {
            throw new IllegalStateException("Endpoint \"" + method + "\" did not send an output.");
        }

        return true;
    }

    // Requires "Authorization: Bearer <token>" with the configured token, compared in constant time; a missing or wrong token gives a BertilUnauthorizedException (a 401) that never shows the token.
    // An empty configured token turns the check off, which is the default, so the server needs no token unless the user sets one.
    private void checkToken(HttpServerExchange httpServerExchange) throws BertilUnauthorizedException {
        String expectedToken = this.configuration.getWebserverAuthenticationToken();
        if (expectedToken.isEmpty()) {
            return;
        }
        String authorization = httpServerExchange.getRequestHeaders().getFirst("Authorization");

        // The scheme is case-insensitive, as RFC 7235 says; anything that is not "Bearer " followed by the token is refused
        String scheme = "Bearer ";
        boolean hasScheme = authorization != null && authorization.regionMatches(true, 0, scheme, 0, scheme.length());
        String givenToken = hasScheme ? authorization.substring(scheme.length()) : "";

        // MessageDigest.isEqual compares every byte, so the time taken doesn't show how much of the token was right
        boolean tokenMatches = MessageDigest.isEqual(
                givenToken.getBytes(StandardCharsets.UTF_8),
                expectedToken.getBytes(StandardCharsets.UTF_8)
        );

        if (!hasScheme) {
            throw new BertilUnauthorizedException("The request needs the header \"Authorization: Bearer <token>\".");
        }
        if (!tokenMatches) {
            throw new BertilUnauthorizedException("The token in the \"Authorization\" header is wrong.");
        }
    }

    // Whether the Host header names this server, with its port (ignoring case): "localhost", "127.0.0.1" or the bind IP, and any IPv4 address when it listens on every interface.
    // Never another name, so a domain pointed at this server (DNS rebinding) is refused.
    private boolean isAllowedHost(String host) {
        if (host == null) {
            return false;
        }
        String port = ":" + this.configuration.getWebserverPort();
        String lowerCaseHost = host.trim().toLowerCase(Locale.ROOT);
        if (!lowerCaseHost.endsWith(port)) {
            return false;
        }
        String name = lowerCaseHost.substring(0, lowerCaseHost.length() - port.length());
        String bindIP = this.configuration.getWebserverBindIP();
        if (name.equals("localhost") || name.equals("127.0.0.1") || name.equals(bindIP)) {
            return true;
        }
        return bindIP.equals("0.0.0.0") && NetworkUtil.isIPv4(name);
    }

    // Whether a browser request from the origin may call an endpoint: the configured CORS origin, or this server's own pages, whose origin is "http://" and the Host (already checked by isAllowedHost).
    private boolean isAllowedOrigin(String origin, String host) {
        return origin.equals(this.configuration.getWebserverCORSAllowedOrigin()) || origin.equalsIgnoreCase("http://" + host.trim());
    }

    // Sends a GET or HEAD request for "/" or "/dashboard" (no slash at the end) on to the dashboard, so the short addresses work too; returns false for every other request.
    private boolean handleDashboardRedirect(ConnectionData connectionData, ExchangeOutput exchangeOutput) {

        RequestMethod requestMethod = connectionData.getRequestMethod();
        if (requestMethod != RequestMethod.GET && requestMethod != RequestMethod.HEAD) {
            return false;
        }

        String path = connectionData.getPath();
        if (!path.equals("/") && !(path + "/").equals(DASHBOARD_PATH)) {
            return false;
        }

        exchangeOutput.send302Redirect(DASHBOARD_PATH);

        return true;
    }

    // Sends the file from the public folder for a GET or HEAD request; returns false when there is no such file.
    private boolean handleStaticFile(ConnectionData connectionData, ExchangeOutput exchangeOutput) throws BertilException {

        RequestMethod requestMethod = connectionData.getRequestMethod();
        if (requestMethod != RequestMethod.GET && requestMethod != RequestMethod.HEAD) {
            return false;
        }

        Path file = this.staticFileService.find(connectionData.getPath());
        if (file == null) {
            return false;
        }

        exchangeOutput.send200File(
                ContentType.getByFileName(file.getFileName().toString()),
                FileUtil.readFileToByteArray(file.toFile())
        );

        return true;
    }

}
