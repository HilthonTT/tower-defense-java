package com.hilthongames.towerdefense.backend.common.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.hilthongames.towerdefense.backend.common.Result;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WebServerTest {
    private WebServer server;

    @BeforeEach
    void start() {
        Router router = new Router();
        router.open("GET", "/things/{id}", r -> Result.ok(Response.ok(Map.of("id", r.path("id")))));
        router.open("PUT", "/things/{id}", r -> Result.ok(Response.noContent()));
        server = new WebServer(new WebServer.Options(0, new TrustedProxies(""),
                new RateLimiter(1, Duration.ofMinutes(1)), Set.of()), router, null);
        server.start();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    private HttpResponse<String> send(String method, String path) throws Exception {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                        .method(method, HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void aWrongMethodTellsWhichOnesWork() throws Exception {
        HttpResponse<String> answer = send("DELETE", "/things/1");
        assertEquals(405, answer.statusCode());
        assertEquals(Optional.of("GET, PUT"), answer.headers().firstValue("Allow"));
    }

    @Test
    void anUnknownPathIsNotFound() throws Exception {
        HttpResponse<String> answer = send("GET", "/nothing");
        assertEquals(404, answer.statusCode());
        assertEquals(Optional.empty(), answer.headers().firstValue("Allow"));
    }
}
