package com.hilthongames.towerdefense.backend.common.web;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Json;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Writes responses; errors as RFC 9457 problem details. */
final class Replies {
    private Replies() {
    }

    static Response problem(ApiError error, String requestId) {
        return problem(error.status(), error.code(), error.message(), requestId, error.errors());
    }

    static Response problem(int status, String code, String detail, String requestId) {
        return problem(status, code, detail, requestId, List.of());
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

    static void send(HttpExchange exchange, Response response, String requestId) throws IOException {
        exchange.getResponseHeaders().set("X-Request-Id", requestId);
        if (response.body() == null) {
            exchange.sendResponseHeaders(response.status(), -1);
            return;
        }
        byte[] bytes = Json.write(response.body()).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type",
                response.status() >= 400 ? "application/problem+json" : "application/json");
        if (exchange.getRequestMethod().equals("HEAD")) {
            // Only the headers; they still tell how long the answer to GET is.
            exchange.getResponseHeaders().set("Content-Length", Integer.toString(bytes.length));
            exchange.sendResponseHeaders(response.status(), -1);
            return;
        }
        exchange.sendResponseHeaders(response.status(), bytes.length);
        exchange.getResponseBody().write(bytes);
    }
}
