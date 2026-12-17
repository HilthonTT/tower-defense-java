package com.hilthongames.towerdefense.backend.common.web;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import java.util.Set;

/** Lets pages from the configured websites call this API from a browser. */
final class Cors {
    private final Set<String> origins;

    Cors(Set<String> origins) {
        this.origins = Set.copyOf(origins);
    }

    /**
     * Adds the headers a browser needs, for the configured websites only.
     *
     * @return true for a preflight request, which needs no further answer
     */
    boolean apply(HttpExchange exchange) {
        Headers headers = exchange.getResponseHeaders();
        if (!origins.isEmpty()) {
            // On every response, so a cache never serves one origin's answer to another.
            headers.set("Vary", "Origin");
        }
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        if (origin == null || !origins.contains(origin)) {
            return false;
        }
        headers.set("Access-Control-Allow-Origin", origin);
        // Without this, scripts cannot read the request id or how long to wait after a 429.
        headers.set("Access-Control-Expose-Headers", "X-Request-Id, Retry-After, traceparent");
        if (!exchange.getRequestMethod().equals("OPTIONS")) {
            return false;
        }
        headers.set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE");
        // X-Api-Key is how admin pages authenticate without a staff token.
        headers.set("Access-Control-Allow-Headers", "Authorization, Content-Type, X-Api-Key, traceparent");
        headers.set("Access-Control-Max-Age", "600");
        return true;
    }
}
