package com.hilthongames.towerdefense.backend;

import com.hilthongames.towerdefense.backend.common.Module;
import com.hilthongames.towerdefense.backend.common.auth.AdminKey;
import com.hilthongames.towerdefense.backend.common.auth.LocalTokens;
import com.hilthongames.towerdefense.backend.common.auth.OidcTokens;
import com.hilthongames.towerdefense.backend.common.auth.PasswordHasher;
import com.hilthongames.towerdefense.backend.common.auth.Tokens;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.db.Migrator;
import com.hilthongames.towerdefense.backend.common.events.EventBus;
import com.hilthongames.towerdefense.backend.common.telemetry.TelemetryExporter;
import com.hilthongames.towerdefense.backend.common.web.RateLimiter;
import com.hilthongames.towerdefense.backend.common.web.Router;
import com.hilthongames.towerdefense.backend.common.web.WebServer;
import com.hilthongames.towerdefense.backend.modules.economy.EconomyModule;
import com.hilthongames.towerdefense.backend.modules.leaderboard.LeaderboardsModule;
import com.hilthongames.towerdefense.backend.modules.players.PlayersModule;
import com.hilthongames.towerdefense.backend.modules.runs.RunsModule;
import com.hilthongames.towerdefense.backend.modules.staff.StaffModule;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The whole backend: creates every part, connects them, and stops them in order. */
public final class App implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(App.class);
    /** Longer than any game, so nobody is signed out before the result is in. */
    private static final int PLAYER_SESSION_MINUTES = 12 * 60;
    private static final int STAFF_SESSION_MINUTES = 60;

    /** What must be closed, the newest first. */
    private final Deque<AutoCloseable> resources = new ArrayDeque<>();
    private final Db db;
    private final EventBus bus;
    private final WebServer web;
    private final RunsModule runs;
    private final ScheduledExecutorService housekeeping;

    /** Connects to the database and migrates it; nothing is served before {@link #start}. */
    public App(Config config, Clock clock, EventBus.Options eventOptions) {
        try {
            if (config.telemetry() != null) {
                // First, so it also exports what the other parts log while they stop.
                closeLater(new TelemetryExporter(config.telemetry().endpoint(), config.telemetry().serviceName(),
                        config.telemetry().metricInterval()));
            }
            PasswordHasher hasher = closeLater(new PasswordHasher());
            db = new Db(closeLater(connect(config.database())));
            bus = closeLater(eventBus(config, clock, eventOptions));

            PlayersModule players = new PlayersModule(db, bus, clock, hasher,
                    new LocalTokens(config.tokenSecret(), LocalTokens.PLAYERS, PLAYER_SESSION_MINUTES));
            EconomyModule economy = new EconomyModule(db, players);
            runs = new RunsModule(db, bus, clock, economy);
            StaffModule staff = new StaffModule(db, clock, hasher, staffTokens(config));
            List<Module> modules = List.of(staff, players, economy, runs, new LeaderboardsModule(db, clock));

            Migrator migrator = new Migrator(db);
            Router router = new Router();
            for (Module module : modules) {
                migrator.migrate(module.schema(), module.migrations());
                bus.addModule(module.schema());
                module.subscriptions(bus);
                module.routes(router);
            }
            new SystemEndpoints(db, bus).routes(router);

            web = closeLater(new WebServer(new WebServer.Options(config.port(), config.trustedProxies(),
                    new RateLimiter(config.loginAttemptsPerMinute(), Duration.ofMinutes(1)), config.corsOrigins()),
                    router, new AppAuthenticator(new AdminKey(config.adminApiKey()), players, staff)));
            housekeeping = Executors.newSingleThreadScheduledExecutor(
                    Thread.ofPlatform().daemon().name("housekeeping").factory());
            closeLater(housekeeping::shutdownNow);
        } catch (RuntimeException e) {
            close();
            throw e;
        }
    }

    private static HikariDataSource connect(Config.Database database) {
        HikariConfig pool = new HikariConfig();
        pool.setJdbcUrl(database.url());
        pool.setUsername(database.user());
        pool.setPassword(database.password());
        pool.setMaximumPoolSize(database.poolSize());
        // Below Docker's 5-second health check, so /ready can still answer when the database is down.
        pool.setConnectionTimeout(3_000);
        // A dead network connection fails after a minute instead of blocking for ever.
        pool.addDataSourceProperty("socketTimeout", "60");
        pool.addDataSourceProperty("tcpKeepAlive", "true");
        return new HikariDataSource(pool);
    }

    private EventBus eventBus(Config config, Clock clock, EventBus.Options eventOptions) {
        EventBus.Options options = eventOptions.withWorkers(config.eventWorkers());
        return config.rabbitMq() == null ? EventBus.inProcess(db, clock, options)
                : EventBus.rabbitMq(db, clock, options, config.rabbitMq().url(), config.rabbitMq().exchange());
    }

    private static Tokens staffTokens(Config config) {
        return config.oidc() == null
                ? new LocalTokens(config.tokenSecret(), LocalTokens.STAFF, STAFF_SESSION_MINUTES)
                : new OidcTokens(config.oidc().issuer(), config.oidc().audience(), config.oidc().jwksUrl());
    }

    public void start() {
        bus.start();
        web.start();
        housekeeping.scheduleWithFixedDelay(this::cleanUp, 1, 5, TimeUnit.MINUTES);
        LOG.info("Tower defense backend is listening on port {}", web.port());
    }

    private void cleanUp() {
        try {
            int abandoned = runs.abandonStale();
            if (abandoned > 0) {
                LOG.info("Abandoned {} games that never reported a result", abandoned);
            }
            bus.purge();
        } catch (RuntimeException e) {
            LOG.warn("Housekeeping failed; it will run again in five minutes.", e);
        }
    }

    public int port() {
        return web.port();
    }

    private <T extends AutoCloseable> T closeLater(T resource) {
        resources.push(resource);
        return resource;
    }

    /**
     * Stops in order: no new requests, then no new events, then the database. A
     * part that fails to stop does not keep the others open.
     */
    @Override
    public void close() {
        while (!resources.isEmpty()) {
            try {
                resources.pop().close();
            } catch (Exception e) {
                LOG.warn("A part of the backend did not stop cleanly.", e);
            }
        }
    }
}
