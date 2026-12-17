package com.hilthongames.towerdefense.backend.common.web;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Ids;
import com.hilthongames.towerdefense.backend.common.Json;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.auth.Caller;
import com.hilthongames.towerdefense.backend.common.telemetry.Metrics;
import com.hilthongames.towerdefense.backend.common.telemetry.Tracing;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLTransientConnectionException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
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
    private final Authenticator authenticator;
    private final Options options;
    private final HttpServer server;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public WebServer(Options options, Router router, Authenticator authenticator) {
        this.options = options;
        this.router = router;
        this.authenticator = authenticator;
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
            Response response;
            try {
                response = switch (isPreflight(exchange) ? Result.ok(Response.noContent())
                        : dispatch(exchange, match)) {
                    case Result.Success<Response>(Response value) -> value;
                    case Result.Failure<Response>(ApiError error) -> problem(
                            error.status(), error.code(), error.message(), requestId, error.errors());
                };
            } catch (RuntimeException e) {
                if (e.getCause() instanceof SQLTransientConnectionException) {
                    LOG.error("Request {}: no database connection available", requestId, e);
                    response = problem(503, "unavailable", "The service is busy. Try again shortly.", requestId,
                            List.of());
                } else {
                    LOG.error("Request {} {} {} failed", requestId, exchange.getRequestMethod(),
                            exchange.getRequestURI().getPath(), e);
                    response = problem(500, "server_error", "An unexpected error occurred.", requestId, List.of());
                }
            }
            span.with("http.response.status_code", Integer.toString(response.status()));
            if (response.status() >= 500) {
                span.failed("status " + response.status());
            }
            send(exchange, response, requestId);
            Metrics.global().seconds("http.server.request.duration", (System.nanoTime() - started) / 1e9,
                    Map.of("http.request.method", match == null ? "other" : method, "http.route", route,
                            "http.response.status_code", Integer.toString(response.status())));
        }
    }

    /** Adds the headers a browser needs, for the configured websites only. */
    private boolean isPreflight(HttpExchange exchange) {
        Headers headers = exchange.getResponseHeaders();
        if (!options.corsOrigins().isEmpty()) {
            // On every response, so a cache never serves one origin's answer to another.
            headers.set("Vary", "Origin");
        }
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        if (origin == null || !options.corsOrigins().contains(origin)) {
            return false;
        }
        headers.set("Access-Control-Allow-Origin", origin);
        if (!exchange.getRequestMethod().equals("OPTIONS")) {
            return false;
        }
        headers.set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE");
        headers.set("Access-Control-Allow-Headers", "Authorization, Content-Type");
        headers.set("Access-Control-Max-Age", "600");
        return true;
    }

    /** Who is calling: a player, staff, or nobody in particular. */
    private record Identity(UUID playerId, Caller caller) {
    }

    private Result<Response> dispatch(HttpExchange exchange, Router.Match match) throws IOException {
        if (match == null) {
            return Result.fail(router.knows(exchange.getRequestURI().getPath())
                    ? ApiError.of(405, "method_not_allowed", "This path does not support that method.")
                    : ApiError.notFound("This path"));
        }
        // Checked before the body is read, so strangers cannot make the server read
        // large bodies.
        return identify(exchange, match.route().access()).flatMap(identity -> {
            byte[] body = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
            if (body.length > MAX_BODY_BYTES) {
                return Result.fail(ApiError.of(413, "too_large", "The request body may be at most 256 KB."));
            }
            Result<Response> result = query(exchange.getRequestURI().getRawQuery())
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

    private Result<Identity> identify(HttpExchange exchange, Router.Access access) {
        return switch (access) {
            case Router.Open open -> open.limited() ? limitLogin(exchange) : Result.ok(new Identity(null, null));
            case Router.Player player -> Result.of(
                    Optional.ofNullable(bearer(exchange)).flatMap(authenticator::playerFor)
                            .map(playerId -> new Identity(playerId, null)),
                    () -> unauthorized("Sign in first."));
            case Router.Admin admin -> Result.of(
                    authenticator.callerFor(apiKey(exchange), bearer(exchange)),
                    () -> unauthorized("Sign in as staff, or send the admin key."))
                    .flatMap(caller -> admin.permission() == null
                            || caller.permissions().contains(admin.permission())
                                    ? Result.ok(new Identity(null, caller))
                                    : Result.fail(ApiError.of(403, "forbidden",
                                            "This needs the permission " + admin.permission() + ".")));
        };
    }

    private Result<Identity> limitLogin(HttpExchange exchange) {
        String client = options.proxies().clientIp(exchange.getRemoteAddress().getAddress(),
                exchange.getRequestHeaders().get("X-Forwarded-For"));
        long wait = options.loginLimiter().secondsToWait(client);
        if (wait == 0) {
            return Result.ok(new Identity(null, null));
        }
        exchange.getResponseHeaders().set("Retry-After", Long.toString(wait));
        return Result.fail(ApiError.of(429, "too_many_attempts",
                "Too many attempts. Try again in " + wait + " seconds."));
    }

    private static String apiKey(HttpExchange exchange) {
        return exchange.getRequestHeaders().getFirst("X-Api-Key");
    }

    private static String bearer(HttpExchange exchange) {
        String header = exchange.getRequestHeaders().getFirst("Authorization");
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        String token = header.substring(7).strip();
        return token.isEmpty() ? null : token;
    }

    private static ApiError unauthorized(String message) {
        return ApiError.of(401, "unauthorized", message);
    }

    private static Result<Map<String, String>> query(String raw) {
        Map<String, String> values = new HashMap<>();
        if (raw != null) {
            for (String pair : raw.split("&")) {
                int equals = pair.indexOf('=');
                if (equals > 0) {
                    try {
                        values.put(URLDecoder.decode(pair.substring(0, equals), StandardCharsets.UTF_8),
                                URLDecoder.decode(pair.substring(equals + 1), StandardCharsets.UTF_8));
                    } catch (IllegalArgumentException e) {
                        return Result.fail(ApiError.invalid("The query string is not valid."));
                    }
                }
            }
        }
        return Result.ok(values);
    }

    private static Response problem(int status, String code, String detail, String requestId,
            List<ApiError.FieldError> errors) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", code);
        body.put("status", status);
        body.put("detail", detail);
        body.put("requestId", requestId);
        if (!errors.isEmpty()) {
            body.put("errors", errors);
        }
        return new Response(status, body);
    }

    private static void send(HttpExchange exchange, Response response, String requestId) throws IOException {
        exchange.getResponseHeaders().set("X-Request-Id", requestId);
        if (response.body() == null) {
            exchange.sendResponseHeaders(response.status(), -1);
            return;
        }
        byte[] bytes = Json.write(response.body()).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type",
                response.status() >= 400 ? "application/problem+json" : "application/json");
        exchange.sendResponseHeaders(response.status(), bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    @Override
    public void close() {
        server.stop(2);
        executor.close();
    }
}
