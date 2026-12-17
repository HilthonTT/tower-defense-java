package com.hilthongames.towerdefense.backend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hilthongames.towerdefense.backend.common.ApiError;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);
    private static final ObjectMapper json = new ObjectMapper();

    private final HttpServer server;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final DataSource database;

    /** @param database null when no database is configured; /ready then reports ready. */
    public Main(int port, DataSource database) throws IOException {
        this.database = database;
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.setExecutor(executor);
        server.createContext("/", this::handle);
    }

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(env("PORT", "8080"));
        HikariDataSource database = createDatabase();
        Main app = new Main(port, database);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            app.stop();
            if (database != null) {
                database.close();
            }
        }));
        app.start();
    }

    public void start() {
        server.start();
        log.info("Listening on port {}", port());
    }

    public void stop() {
        server.stop(2);
        executor.close();
    }

    public int port() {
        return server.getAddress().getPort();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            String path = exchange.getRequestURI().getPath();
            if (!"GET".equals(exchange.getRequestMethod())) {
                send(exchange, ApiError.of(405, "method_not_allowed", "Only GET is supported here."));
            } else if (path.equals("/health")) {
                send(exchange, 200, Map.of("status", "up"));
            } else if (path.equals("/ready")) {
                if (databaseReachable()) {
                    send(exchange, 200, Map.of("status", "ready"));
                } else {
                    send(exchange, ApiError.of(503, "not_ready", "The database cannot be reached."));
                }
            } else {
                send(exchange, ApiError.notFound("Endpoint " + path));
            }
        } catch (RuntimeException e) {
            log.error("Request failed", e);
        }
    }

    private boolean databaseReachable() {
        if (database == null) {
            return true;
        }
        try (Connection connection = database.getConnection()) {
            return connection.isValid(2);
        } catch (SQLException e) {
            log.warn("Database check failed: {}", e.getMessage());
            return false;
        }
    }

    private static void send(HttpExchange exchange, ApiError error) throws IOException {
        send(exchange, error.status(), error);
    }

    private static void send(HttpExchange exchange, int status, Object body) throws IOException {
        byte[] bytes = json.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static HikariDataSource createDatabase() {
        String url = System.getenv("DATABASE_URL");
        if (url == null || url.isBlank()) {
            log.warn("DATABASE_URL is not set; running without a database");
            return null;
        }
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(url);
        config.setUsername(env("DATABASE_USER", "game"));
        config.setPassword(System.getenv("DATABASE_PASSWORD"));
        // Start even if the database is not up yet; /ready reports it.
        config.setInitializationFailTimeout(-1);
        // Fail fast when the database is down, so requests and /ready answer within
        // Docker's 5-second health check instead of hanging for Hikari's default 30 seconds.
        config.setConnectionTimeout(3_000);
        return new HikariDataSource(config);
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}