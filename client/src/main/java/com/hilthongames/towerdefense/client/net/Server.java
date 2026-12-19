package com.hilthongames.towerdefense.client.net;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.hilthongames.towerdefense.rules.Action;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.TowerType;

import javafx.application.Platform;

/** Talks to the backend. Every answer, also a failure, arrives on the JavaFX thread. */
public final class Server {
    public record Player(String id, String username, long xp, int level, long levelXp, Long nextLevelXp) {
    }

    public record Session(String token, Player player) {
    }

    public record Wallet(long coins, long gems) {
    }

    public record Offer(TowerType tower, String currency, long price) {
    }

    public record Best(String map, long score, int stars, int wins, int games) {
    }

    public record Run(String id, List<TowerType> towers, boolean won, long score, int stars, int wavesCleared, int coins,
            int xp) {
    }

    public record Entry(long rank, String playerId, String username, long bestScore, int wins, int games) {
    }

    /** @param name the id of the map */
    public record Board(String name, String period, List<Entry> entries) {
    }

    private static final System.Logger LOG = System.getLogger(Server.class.getName());
    private static final ObjectMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final URI address;
    private final Executor answers;
    private final Duration patience;
    private volatile String token;

    /** @throws IllegalArgumentException when the text is not a web address */
    public Server(String address) {
        this(address, Platform::runLater, Duration.ofSeconds(15));
    }

    /**
     * @param answers  runs the callbacks
     * @param patience how long a request may take, from connecting to the last byte of the answer
     */
    Server(String address, Executor answers, Duration patience) {
        URI uri = URI.create(address.strip().replaceAll("/+$", ""));
        if (uri.getHost() == null
                || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
            throw new IllegalArgumentException("The address must start with http:// or https://");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("The address must not contain ? or #");
        }
        this.address = uri;
        this.answers = answers;
        this.patience = patience;
    }

    public void register(String username, String password, Consumer<Reply<Session>> then) {
        signIn("/v1/players/register", username, password, then);
    }

    public void login(String username, String password, Consumer<Reply<Session>> then) {
        signIn("/v1/players/login", username, password, then);
    }

    private void signIn(String path, String username, String password, Consumer<Reply<Session>> then) {
        call("POST", path, Map.of("username", username, "password", password), Session.class, reply -> {
            if (reply instanceof Reply.Ok<Session>(Session session)) {
                token = session.token();
            }
            then.accept(reply);
        });
    }

    public void me(Consumer<Reply<Player>> then) {
        call("GET", "/v1/me", null, Player.class, then);
    }

    public void wallet(Consumer<Reply<Wallet>> then) {
        call("GET", "/v1/me/wallet", null, Wallet.class, then);
    }

    public void towers(Consumer<Reply<TowerType[]>> then) {
        call("GET", "/v1/me/towers", null, TowerType[].class, then);
    }

    public void unlock(TowerType tower, Consumer<Reply<TowerType[]>> then) {
        call("POST", "/v1/me/towers/" + tower.name(), null, TowerType[].class, then);
    }

    public void shop(Consumer<Reply<Offer[]>> then) {
        call("GET", "/v1/shop", null, Offer[].class, then);
    }

    public void best(Consumer<Reply<Best[]>> then) {
        call("GET", "/v1/me/maps", null, Best[].class, then);
    }

    public void leaderboard(GameMap map, String period, Consumer<Reply<Board>> then) {
        call("GET", "/v1/leaderboards/" + map.id() + "?limit=20&period=" + period, null, Board.class, then);
    }

    public void start(GameMap map, Consumer<Reply<Run>> then) {
        call("POST", "/v1/runs", Map.of("map", map.id(), "rulesVersion", Game.RULES_VERSION), Run.class, then);
    }

    /** Safe to repeat: the backend keeps the first result. */
    public void finish(String run, int ticks, List<Action> actions, Consumer<Reply<Run>> then) {
        // Copied, because the request is written on another thread.
        call("POST", "/v1/runs/" + run + "/finish", Map.of("ticks", ticks, "actions", List.copyOf(actions)),
                Run.class, then);
    }

    private <T> void call(String method, String path, Object body, Class<T> type, Consumer<Reply<T>> then) {
        Thread.ofVirtual().start(() -> {
            Reply<T> reply = send(method, path, body, type);
            answers.execute(() -> then.accept(reply));
        });
    }

    private <T> Reply<T> send(String method, String path, Object body, Class<T> type) {
        CompletableFuture<HttpResponse<String>> answer = null;
        try {
            answer = http.sendAsync(request(method, path, body), HttpResponse.BodyHandlers.ofString());
            // The timeout of HttpRequest stops at the headers, so a body that never ends would wait forever.
            return read(answer.get(patience.toMillis(), TimeUnit.MILLISECONDS), type);
        } catch (JsonProcessingException e) {
            return failed(method, path, e);
        } catch (ExecutionException e) {
            return e.getCause() instanceof IOException ? unreachable() : failed(method, path, e);
        } catch (TimeoutException e) {
            answer.cancel(true);
            return unreachable();
        } catch (InterruptedException e) {
            answer.cancel(true);
            Thread.currentThread().interrupt();
            return new Reply.Refused<>(Reply.OFFLINE, "The request was stopped.");
        } catch (RuntimeException e) {
            // Without an answer the screen would wait forever.
            return failed(method, path, e);
        }
    }

    private HttpRequest request(String method, String path, Object body) throws JsonProcessingException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(address + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        String current = token;
        if (current != null) {
            request.header("Authorization", "Bearer " + current);
        }
        return request.build();
    }

    private static <T> Reply<T> read(HttpResponse<String> response, Class<T> type) {
        int status = response.statusCode();
        if (status >= 300) {
            return refused(status, response.body());
        }
        try {
            T value = JSON.readValue(response.body(), type);
            if (value != null) {
                return new Reply.Ok<>(value);
            }
        } catch (JsonProcessingException e) {
            LOG.log(System.Logger.Level.WARNING, "Cannot read the answer as " + type.getSimpleName(), e);
        }
        return new Reply.Refused<>(Reply.ERROR, "The server sent an answer that this game does not understand.");
    }

    /** Not every refusal is a problem document: a proxy in front of the backend answers with a web page. */
    private static <T> Reply<T> refused(int status, String body) {
        String code = Reply.ERROR;
        String message = "The server answered with error " + status + ".";
        try {
            JsonNode problem = JSON.readTree(body);
            code = problem.path("title").asText(code);
            message = problem.path("detail").asText(message);
        } catch (JsonProcessingException e) {
            // The status is all there is to tell.
        }
        return new Reply.Refused<>(code, message);
    }

    private static <T> Reply<T> unreachable() {
        return new Reply.Refused<>(Reply.OFFLINE, "The server cannot be reached.");
    }

    private static <T> Reply<T> failed(String method, String path, Exception e) {
        LOG.log(System.Logger.Level.ERROR, "Cannot send " + method + " " + path, e);
        return new Reply.Refused<>(Reply.CLIENT_ERROR, "The game could not send this request.");
    }
}
