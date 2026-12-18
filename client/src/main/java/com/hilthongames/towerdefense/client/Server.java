package com.hilthongames.towerdefense.client;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.hilthongames.towerdefense.rules.Action;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.TowerType;

import javafx.application.Platform;

public final class Server {
    record Player(String id, String username, long xp, int level, long levelXp, Long nextLevelXp) {
    }

    record Session(String token, Player player) {
    }

    record Wallet(long coins, long gems) {
    }

    record Offer(TowerType tower, String currency, long price) {
    }

    record Best(String map, long score, int stars, int wins, int games) {
    }

    record Run(String id, List<TowerType> towers, boolean won, long score, int stars, int wavesCleared, int coins,
            int xp) {
    }

    record Entry(long rank, String playerId, String username, long bestScore, int wins, int games) {
    }

    record Board(String map, String period, List<Entry> entries) {
    }

    private static final ObjectMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final URI address;
    private volatile String token;

    /** @throws IllegalArgumentException when the text is not a web address */
    public Server(final String address) {
        URI uri = URI.create(address.strip().replaceAll("/+$", ""));
        if (uri.getHost() == null || !("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))) {
            throw new IllegalArgumentException("The address must start with http:// or https://");
        }
        this.address = uri;
    }

    void register(String username, String password, Consumer<Reply<Session>> then) {
        signIn("/v1/players/register", username, password, then);
    }

    void login(String username, String password, Consumer<Reply<Session>> then) {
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

    void me(Consumer<Reply<Player>> then) {
        call("GET", "/v1/me", null, Player.class, then);
    }

    void wallet(Consumer<Reply<Wallet>> then) {
        call("GET", "/v1/me/wallet", null, Wallet.class, then);
    }

    void towers(Consumer<Reply<TowerType[]>> then) {
        call("GET", "/v1/me/towers", null, TowerType[].class, then);
    }

    void unlock(TowerType tower, Consumer<Reply<TowerType[]>> then) {
        call("POST", "/v1/me/towers/" + tower.name(), null, TowerType[].class, then);
    }

    void shop(Consumer<Reply<Offer[]>> then) {
        call("GET", "/v1/shop", null, Offer[].class, then);
    }

    void best(Consumer<Reply<Best[]>> then) {
        call("GET", "/v1/me/maps", null, Best[].class, then);
    }

    void leaderboard(GameMap map, String period, Consumer<Reply<Board>> then) {
        call("GET", "/v1/leaderboards/" + map.id() + "?limit=20&period=" + period, null, Board.class, then);
    }

    void start(GameMap map, Consumer<Reply<Run>> then) {
        call("POST", "/v1/runs", Map.of("map", map.id(), "rulesVersion", Game.RULES_VERSION), Run.class, then);
    }

    /** Safe to repeat: the backend keeps the first result. */
    void finish(String run, int ticks, List<Action> actions, Consumer<Reply<Run>> then) {
        call("POST", "/v1/runs/" + run + "/finish", Map.of("ticks", ticks, "actions", actions), Run.class, then);
    }

    private <T> void call(String method, String path, Object body, Class<T> type, Consumer<Reply<T>> then) {
        Thread.ofVirtual().start(() -> {
            Reply<T> reply = send(method, path, body, type);
            Platform.runLater(() -> then.accept(reply));
        });
    }

    private <T> Reply<T> send(String method, String path, Object body, Class<T> type) {
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(address + path))
                    .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json")
                    .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                            : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));

            if (token != null) {
                request.header("Authorization", "Bearer " + token);
            }

            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 300) {
                return new Reply.Ok<>(JSON.readValue(response.body(), type));
            }

            JsonNode problem = JSON.readTree(response.body());

            return new Reply.Refused<>(problem.path("title").asText("error"),
                    problem.path("detail").asText("The server answered with error " + response.statusCode() + "."));
        } catch (IOException e) {
            return new Reply.Refused<>(Reply.OFFLINE, "The server cannot be reached.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Reply.Refused<>(Reply.OFFLINE, "The request was stopped.");
        }
    }
}
