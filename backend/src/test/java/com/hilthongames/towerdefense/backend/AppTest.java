package com.hilthongames.towerdefense.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hilthongames.towerdefense.backend.common.events.EventBus;
import com.hilthongames.towerdefense.rules.Game;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** The whole backend over HTTP. Needs an empty PostgreSQL database; see the README. */
@EnabledIfEnvironmentVariable(named = "TEST_DATABASE_URL", matches = ".+")
class AppTest {
    private static final String ADMIN_KEY = "k".repeat(40);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient CLIENT = HttpClient.newHttpClient();
    private static App app;

    private record Reply(int status, JsonNode body) {
    }

    @BeforeAll
    static void start() {
        app = new App(Config.from(Map.of("PORT", "0", "ADMIN_API_KEY", ADMIN_KEY,
                "DATABASE_URL", System.getenv("TEST_DATABASE_URL"),
                "DATABASE_USER", System.getenv().getOrDefault("TEST_DATABASE_USER", "game"),
                "DATABASE_PASSWORD", System.getenv().getOrDefault("TEST_DATABASE_PASSWORD", "game"))),
                Clock.systemUTC(), EventBus.Options.DEFAULT);
        app.start();
    }

    @AfterAll
    static void stop() {
        if (app != null) {
            app.close();
        }
    }

    private static Reply call(String method, String path, String body, String... headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + app.port() + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        if (headers.length > 0) {
            request.headers(headers);
        }
        HttpResponse<String> response = CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), JSON.readTree(response.body()));
    }

    private static Reply register(String username) throws Exception {
        return call("POST", "/v1/players/register",
                "{\"username\":\"" + username + "\",\"password\":\"long-enough\"}");
    }

    private static String uniqueName() {
        return "p" + UUID.randomUUID().toString().substring(0, 12);
    }

    @Test
    void reportsItsHealth() throws Exception {
        assertEquals("up", call("GET", "/health", null).body().get("status").asText());
        assertEquals("ready", call("GET", "/ready", null).body().get("status").asText());
    }

    @Test
    void unknownPathIsAProblem() throws Exception {
        Reply reply = call("GET", "/nope", null);
        assertEquals(404, reply.status());
        assertEquals("not_found", reply.body().get("title").asText());
    }

    @Test
    void playerAndStaffAccessAreKeptApart() throws Exception {
        Reply session = register(uniqueName());
        assertEquals(201, session.status());
        assertEquals(12 * 60, session.body().get("expiresInMinutes").asInt());
        String bearer = "Bearer " + session.body().get("token").asText();

        assertEquals(200, call("GET", "/v1/me", null, "Authorization", bearer).status());
        assertEquals(401, call("GET", "/v1/me", null).status());
        assertEquals(401, call("GET", "/v1/admin/events", null, "Authorization", bearer).status());
        assertEquals(401, call("GET", "/v1/admin/events", null, "X-Api-Key", "wrong").status());
        assertEquals(200, call("GET", "/v1/admin/events", null, "X-Api-Key", ADMIN_KEY).status());
    }

    @Test
    void finishedRunReachesTheOtherModules() throws Exception {
        String name = uniqueName();
        String bearer = "Bearer " + register(name).body().get("token").asText();
        Reply run = call("POST", "/v1/runs", "{\"map\":\"fork\",\"rulesVersion\":" + Game.RULES_VERSION + "}",
                "Authorization", bearer);
        assertEquals(201, run.status(), run.toString());
        String path = "/v1/runs/" + run.body().get("id").asText() + "/finish";
        // Short enough for the check on how fast a game can be played.
        Reply finished = call("POST", path, "{\"ticks\":60,\"actions\":[]}", "Authorization", bearer);
        assertEquals("FINISHED", finished.body().get("status").asText(), finished.toString());
        assertEquals(1, call("GET", "/v1/me/runs", null, "Authorization", bearer).body().get("total").asInt());
        assertEquals(2, call("GET", "/v1/me/towers", null, "Authorization", bearer).body().size());

        // The leaderboards learn about players and runs through events.
        long deadline = System.nanoTime() + 10_000_000_000L;
        JsonNode events;
        do {
            Thread.sleep(50);
            events = call("GET", "/v1/admin/events", null, "X-Api-Key", ADMIN_KEY).body();
        } while (events.get("undelivered").asLong() > 0 && System.nanoTime() < deadline);
        assertEquals(0, events.get("undelivered").asLong());
        for (JsonNode subscription : events.get("subscriptions")) {
            assertEquals(0, subscription.get("failed").asLong(), subscription.toString());
            if (subscription.get("event").asText().equals("RunFinished")) {
                assertTrue(subscription.get("handled").asLong() > 0, subscription.toString());
            }
        }
    }
}
