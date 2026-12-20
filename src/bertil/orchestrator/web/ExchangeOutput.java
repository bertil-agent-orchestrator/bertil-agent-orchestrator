package bertil.orchestrator.web;

import bertil.orchestrator.configuration.Configuration;
import bertil.orchestrator.utils.JSONUtil;
import io.undertow.server.HttpServerExchange;
import io.undertow.util.Headers;
import io.undertow.util.HttpString;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class ExchangeOutput {

    private static final int STATUS_OK = 200;
    private static final int STATUS_FOUND = 302;
    private static final int STATUS_BAD_REQUEST = 400;
    private static final int STATUS_UNAUTHORIZED = 401;
    private static final int STATUS_NOT_FOUND = 404;
    private static final int STATUS_INTERNAL_ERROR = 500;

    private final Configuration configuration;
    private final String requestOrigin;
    private final HttpServerExchange exchange;
    private final OutputStream out;

    private boolean outputSent;

    // Wraps one request's exchange; the output stream is taken right away, which requires that startBlocking() was called first.
    public ExchangeOutput(
            Configuration configuration,
            String requestOrigin,
            HttpServerExchange exchange
    ) {
        this.configuration = configuration;
        this.requestOrigin = requestOrigin;
        this.exchange = exchange;
        this.out = exchange.getOutputStream();
        this.outputSent = false;
    }

    // Sends a 200 with plain text.
    public void send200String(String content) {
        this.sendString(STATUS_OK, ContentType.TXT, content);
    }

    // Sends a 200 with the object converted to JSON.
    public void send200JSON(Object object) {
        this.sendString(STATUS_OK, ContentType.JSON, JSONUtil.toString(object));
    }

    // Sends a 200 with a file's content, using the content type that matches the file.
    public void send200File(ContentType contentType, byte[] content) {
        this.send(STATUS_OK, contentType, content);
    }

    // Sends a 302 to another path on this server, such as "/dashboard/"; temporary, so the browser doesn't remember it if the page moves.
    public void send302Redirect(String path) {
        this.exchange.getResponseHeaders().put(Headers.LOCATION, path);
        this.sendString(STATUS_FOUND, ContentType.TXT, "Moved to " + path);
    }

    // Sends a 400 with the message as plain text, for errors caused by the request.
    public void sendBadRequest(String message) {
        this.sendString(STATUS_BAD_REQUEST, ContentType.TXT, message);
    }

    // Sends a 401 with the message as plain text and a WWW-Authenticate challenge, for a request without the right token; the message must never contain the token.
    public void send401Unauthorized(String message) {
        this.exchange.getResponseHeaders().put(Headers.WWW_AUTHENTICATE, "Bearer");
        this.sendString(STATUS_UNAUTHORIZED, ContentType.TXT, message);
    }

    // Sends a 404 with the message as plain text, for paths with no endpoint and no static file.
    public void send404NotFound(String message) {
        this.sendString(STATUS_NOT_FOUND, ContentType.TXT, message);
    }

    // Sends a 500 with the message as plain text; the message must not reveal internal details.
    public void send500InternalError(String message) {
        this.sendString(STATUS_INTERNAL_ERROR, ContentType.TXT, message);
    }

    // Sends text encoded as UTF-8, which matches the charset in the Content-Type header.
    private void sendString(int status, ContentType contentType, String content) {
        this.send(status, contentType, content.getBytes(StandardCharsets.UTF_8));
    }

    // Writes the full response and closes the stream; a failure here means the client went away.
    // For a HEAD request Undertow sends only the headers and drops the body.
    private void send(int status, ContentType contentType, byte[] content) {
        try {
            this.appendHeaders(status, contentType);
            this.exchange.setResponseContentLength(content.length);
            this.out.write(content);
            this.out.flush();
            this.out.close();
            this.outputSent = true;
        } catch (Throwable throwable) {
            throw new IOExceptionWhileSendingToClient(throwable.getMessage());
        }
    }

    // Sets status, content type, the security headers on every response, and, for cross-origin requests, the CORS headers.
    private void appendHeaders(int status, ContentType contentType) {
        this.exchange.setStatusCode(status);
        this.exchange.getResponseHeaders().put(Headers.CONTENT_TYPE, contentType.getHeaderValue());

        // No other site may frame the server's pages, which stops clickjacking
        this.exchange.getResponseHeaders().put(new HttpString("X-Frame-Options"), "DENY");
        this.exchange.getResponseHeaders().put(new HttpString("Content-Security-Policy"), "frame-ancestors 'none'");
        // The browser must use the Content-Type as sent, and not guess another type from the content
        this.exchange.getResponseHeaders().put(new HttpString("X-Content-Type-Options"), "nosniff");
        // Nothing is cached, so a response such as the team's state is never shown from an old copy
        this.exchange.getResponseHeaders().put(new HttpString("Cache-Control"), "no-store");
        // The CORS headers depend on the request's origin, so a shared cache must keep the responses for each origin apart
        this.exchange.getResponseHeaders().put(new HttpString("Vary"), "Origin");

        if (this.requestOrigin == null) {
            return;
        }

        // Only the one configured origin is allowed, and it has to match exactly; there is no "*"
        if (this.configuration.getWebserverCORSAllowedOrigin().equals(this.requestOrigin)) {
            this.exchange.getResponseHeaders().put(new HttpString("Access-Control-Allow-Origin"), this.requestOrigin);
            // Authorization is not a simple header, so a cross-origin browser call sends it in a preflight that must allow it
            this.exchange.getResponseHeaders().put(new HttpString("Access-Control-Allow-Headers"), "Content-Type, Authorization");
            this.exchange.getResponseHeaders().put(new HttpString("Access-Control-Allow-Methods"), "GET, HEAD, POST, OPTIONS");
            this.exchange.getResponseHeaders().put(new HttpString("Access-Control-Allow-Credentials"), "true");
        } else {
            this.exchange.getResponseHeaders().put(new HttpString("X-Failed-Cors-RequestOrigin"), this.requestOrigin);
        }
    }

    // Whether a response has been sent, so WebServerService can catch endpoints that forget to send one.
    public boolean isOutputSent() {
        return this.outputSent;
    }

    public static class IOExceptionWhileSendingToClient extends RuntimeException {

        // Unchecked, so it passes through the endpoints and WebServerService can treat a client that went away as normal.
        public IOExceptionWhileSendingToClient(String message) {
            super(message);
        }

    }

}
