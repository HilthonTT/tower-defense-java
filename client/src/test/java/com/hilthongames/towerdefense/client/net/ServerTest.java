package com.hilthongames.towerdefense.client.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hilthongames.towerdefense.rules.Action;
import com.hilthongames.towerdefense.rules.GameMap;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ServerTest {
    private static final String SESSION = """
            {"token": "%s", "expiresInMinutes": 60, "player": {"id": "p1", "username": "ann", "active": true,
             "xp": 5, "level": 1, "levelXp": 0, "nextLevelXp": 100}}""";

    private static final Duration PATIENCE = Duration.ofSeconds(15);

    private HttpServer backend;
    private Server server;
    private volatile int status = 200;
    private volatile String answer = "";
    private volatile String authorization;
    private volatile String received;

    @BeforeEach
    void start() throws IOException {
        backend = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        backend.createContext("/", exchange -> {
            try (exchange) {
                authorization = exchange.getRequestHeaders().getFirst("Authorization");
                received = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        backend.start();
        server = new Server(address() + "/", Runnable::run, PATIENCE);
    }

    @AfterEach
    void stop() {
        backend.stop(0);
    }

    @Test
    void readsTheBoardAsTheBackendSendsIt() throws Exception {
        answer = """
                {"name": "crossing", "period": "all-time", "entries": [
                 {"rank": 1, "playerId": "p1", "username": null, "bestScore": 9, "wins": 1, "games": 2}]}""";
        Server.Board board = ok(then -> server.leaderboard(GameMap.QUARRY, "all-time", then));
        assertEquals("crossing", board.name());
        assertEquals(9, board.entries().getFirst().bestScore());
    }

    @Test
    void sendsTheTokenAfterSigningIn() throws Exception {
        answer = SESSION.formatted("secret");
        ok((Consumer<Reply<Server.Session>> then) -> server.login("ann", "password", then));
        assertNull(authorization);
        answer = "{\"coins\": 3, \"gems\": 0}";
        assertEquals(new Server.Wallet(3, 0), ok(server::wallet));
        assertEquals("Bearer secret", authorization);
    }

    @Test
    void sendsTheRecordingOfAGame() throws Exception {
        answer = "{\"id\": \"r1\", \"status\": \"FINISHED\", \"towers\": [\"GUNNER\"], \"won\": true}";
        assertTrue(ok((Consumer<Reply<Server.Run>> then) -> server.finish("r1", 7, List.of(Action.nextWave(3)), then))
                .won());
        assertTrue(received.contains("\"ticks\":7"), received);
        assertTrue(received.contains("\"type\":\"NEXT_WAVE\""), received);
    }

    @Test
    void passesOnWhyTheBackendRefused() throws Exception {
        status = 409;
        answer = "{\"title\": \"insufficient_funds\", \"status\": 409, \"detail\": \"Not enough coins.\"}";
        Reply.Refused<Server.Wallet> refused = refused(server::wallet);
        assertEquals(new Reply.Refused<>("insufficient_funds", "Not enough coins."), refused);
        assertFalse(refused.mayWorkLater());
    }

    @ParameterizedTest
    @ValueSource(strings = { "<html>Bad Gateway</html>", "", "null" })
    void aRefusalWithoutAProblemDocumentIsNotOffline(String body) throws Exception {
        status = 502;
        answer = body;
        Reply.Refused<Server.Wallet> refused = refused(server::wallet);
        assertEquals(new Reply.Refused<>(Reply.ERROR, "The server answered with error 502."), refused);
        assertTrue(refused.mayWorkLater());
    }

    @ParameterizedTest
    @ValueSource(strings = { "<html>Welcome</html>", "", "null" })
    void anUnreadableAnswerIsNotOffline(String body) throws Exception {
        answer = body;
        assertEquals(Reply.ERROR, refused(server::wallet).code());
    }

    @Test
    void aRequestThatCannotBeMadeStillGetsAnAnswer() throws Exception {
        Reply.Refused<Server.Run> refused = refused(then -> server.finish("not a path", 0, List.of(), then));
        assertEquals(Reply.CLIENT_ERROR, refused.code());
        assertFalse(refused.mayWorkLater());
    }

    @Test
    void aServerThatIsGoneIsOffline() throws Exception {
        backend.stop(0);
        assertEquals(Reply.OFFLINE, refused(server::wallet).code());
    }

    @Test
    void anAnswerThatStopsHalfwayIsOffline() throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        backend.createContext("/v1/me/wallet", exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders(200, 100);
                exchange.getResponseBody().write('{');
                exchange.getResponseBody().flush();
                done.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        server = new Server(address(), Runnable::run, Duration.ofMillis(500));
        try {
            assertEquals(Reply.OFFLINE, refused(server::wallet).code());
        } finally {
            done.countDown();
        }
    }

    @Test
    void tooManyAttemptsMayWorkLater() {
        assertTrue(new Reply.Refused<>("too_many_attempts", "").mayWorkLater());
    }

    @Test
    void acceptsAnyCaseInTheAddress() throws Exception {
        answer = "{\"coins\": 1, \"gems\": 2}";
        server = new Server(" " + address().replace("http", "HTTP") + "// ", Runnable::run, PATIENCE);
        assertEquals(new Server.Wallet(1, 2), ok(server::wallet));
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "localhost:8080", "ftp://localhost", "http://", "http://localhost?a=b",
            "http://localhost/#top", "not an address" })
    void refusesOtherAddresses(String address) {
        assertThrows(IllegalArgumentException.class, () -> new Server(address));
    }

    private String address() {
        return "http://" + backend.getAddress().getAddress().getHostAddress() + ":" + backend.getAddress().getPort();
    }

    private static <T> T ok(Consumer<Consumer<Reply<T>>> call) throws Exception {
        Reply<T> reply = reply(call);
        assertInstanceOf(Reply.Ok.class, reply);
        return ((Reply.Ok<T>) reply).value();
    }

    private static <T> Reply.Refused<T> refused(Consumer<Consumer<Reply<T>>> call) throws Exception {
        Reply<T> reply = reply(call);
        assertInstanceOf(Reply.Refused.class, reply);
        return (Reply.Refused<T>) reply;
    }

    private static <T> Reply<T> reply(Consumer<Consumer<Reply<T>>> call) throws Exception {
        CompletableFuture<Reply<T>> reply = new CompletableFuture<>();
        call.accept(reply::complete);
        return reply.get(10, TimeUnit.SECONDS);
    }
}
