package com.hilthongames.towerdefense.backend.common.web;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Ids;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.telemetry.Metrics;
import com.hilthongames.towerdefense.backend.common.telemetry.Tracing;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.sql.SQLTransientConnectionException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The JDK's HTTP server with one virtual thread per request. Put a TLS proxy in
 * front of it in production.
 */
public final class WebServer implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(WebServer.class);
    private static final int MAX_BODY_BYTES = 256 * 1024;

    static {
        // Read by the JDK server when it loads: limits slow clients and avoids a 40 ms
        // delay on small replies.
        System.setProperty("sun.net.httpserver.maxReqTime", "30");
        System.setProperty("sun.net.httpserver.maxRspTime", "60");
        System.setProperty("sun.net.httpserver.nodelay", "true");
    }

    /**
     * @param loginLimiter per client address
     * @param corsOrigins  websites whose pages may call this API from a browser
     */
    public record Options(int port, TrustedProxies proxies, RateLimiter loginLimiter, Set<String> corsOrigins) {
    }

    private final Router router;
    private final Gatekeeper gatekeeper;
    private final HttpServer server;
    private final Cors cors;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public WebServer(Options options, Router router, Authenticator authenticator) {
        this.router = router;
        this.gatekeeper = new Gatekeeper(authenticator, options.proxies(), options.loginLimiter());
        this.cors = new Cors(options.corsOrigins());
        try {
            server = HttpServer.create(new InetSocketAddress(options.port()), 1024);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot listen on port " + options.port(), e);
        }
        server.createContext("/", this::serve);
        server.setExecutor(executor);
    }

    public void start() {
        server.start();
    }

    public int port() {
        return server.getAddress().getPort();
    }

    private void serve(HttpExchange exchange) throws IOException {
        String requestId = Ids.next().toString();
        long started = System.nanoTime();
        String method = exchange.getRequestMethod();
        Router.Match match = router.find(method, exchange.getRequestURI().getPath());
        // The pattern, never the real path: ids would create a new time series for
        // every player.
        String route = match == null ? "unmatched" : match.route().pattern();
        try (exchange;
                Tracing.Span span = Tracing.start(method + " " + route, Tracing.Kind.SERVER,
                        exchange.getRequestHeaders().getFirst("traceparent"))) {
            exchange.getResponseHeaders().set("traceparent", span.traceParent());
            Response response = answer(exchange, match, requestId);
            span.with("http.response.status_code", Integer.toString(response.status()));
            if (response.status() >= 500) {
                span.failed("status " + response.status());
            }
            Replies.send(exchange, response, requestId);
            Metrics.global().seconds("http.server.request.duration", (System.nanoTime() - started) / 1e9,
                    Map.of("http.request.method", match == null ? "other" : method, "http.route", route,
                            "http.response.status_code", Integer.toString(response.status())));
        }
    }

    /** Never throws because of the handler: what nobody expected becomes a 500 or 503. */
    private Response answer(HttpExchange exchange, Router.Match match, String requestId) throws IOException {
        if (cors.apply(exchange)) {
            return Response.noContent();
        }
        try {
            return switch (dispatch(exchange, match)) {
                case Result.Success<Response>(Response value) -> value;
                case Result.Failure<Response>(ApiError error) -> Replies.problem(error, requestId);
            };
        } catch (RuntimeException e) {
            if (e.getCause() instanceof SQLTransientConnectionException) {
                LOG.error("Request {}: no database connection available", requestId, e);
                return Replies.problem(503, "unavailable", "The service is busy. Try again shortly.", requestId);
            }
            LOG.error("Request {} {} {} failed", requestId, exchange.getRequestMethod(),
                    exchange.getRequestURI().getPath(), e);
            return Replies.problem(500, "server_error", "An unexpected error occurred.", requestId);
        }
    }

    private Result<Response> dispatch(HttpExchange exchange, Router.Match match) throws IOException {
        if (match == null) {
            Set<String> methods = router.methods(exchange.getRequestURI().getPath());
            if (methods.isEmpty()) {
                return Result.fail(ApiError.notFound("This path"));
            }
            exchange.getResponseHeaders().set("Allow", String.join(", ", methods));
            return Result.fail(ApiError.of(405, "method_not_allowed", "This path does not support that method."));
        }
        // Checked before the body is read, so strangers cannot make the server read
        // large bodies.
        return gatekeeper.identify(exchange, match.route().access()).flatMap(identity -> {
            byte[] body = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
            if (body.length > MAX_BODY_BYTES) {
                return Result.fail(ApiError.of(413, "too_large", "The request body may be at most 256 KB."));
            }
            Result<Response> result = QueryString.parse(exchange.getRequestURI().getRawQuery())
                    .flatMap(query -> match.route().handler().handle(
                            new Request(identity.playerId(), identity.caller(), match.path(), query, body)));
            if (identity.caller() != null && result instanceof Result.Success<Response>
                    && !match.route().method().equals("GET")) {
                LOG.info("Audit: {} did {} {} {}", identity.caller().name(), match.route().method(),
                        match.route().pattern(), match.path());
            }
            return result;
        });
    }

    @Override
    public void close() {
        server.stop(2);
        executor.close();
    }
}
