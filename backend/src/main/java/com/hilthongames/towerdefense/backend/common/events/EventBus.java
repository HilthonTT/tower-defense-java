package com.hilthongames.towerdefense.backend.common.events;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Entity;
import com.hilthongames.towerdefense.backend.common.Ids;
import com.hilthongames.towerdefense.backend.common.Json;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.db.Tx;
import com.hilthongames.towerdefense.backend.common.telemetry.Metrics;
import com.hilthongames.towerdefense.backend.common.telemetry.Tracing;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reliable events between modules.
 *
 * <p>
 * {@link #publish} writes the event to the publisher's outbox in the caller's
 * transaction, so the event
 * exists exactly when the change does. Workers then hand it to the
 * {@link Transport}. Every subscriber runs in a
 * transaction of its own, together with an inbox row that makes a repeated
 * delivery a no-op. No transaction stays
 * open while subscribers run: a worker holds a lease, and if the process dies
 * the lease expires and the event is
 * delivered again.
 *
 * <p>
 * An event that keeps failing is parked in the database, where it survives
 * restarts until someone retries it.
 * Events may arrive out of order.
 */
public final class EventBus implements AutoCloseable {
    public record Options(int maxAttempts, Duration lease, Duration firstRetry, int workersPerModule) {
        public static final Options DEFAULT = new Options(10, Duration.ofSeconds(60), Duration.ofSeconds(1), 2);

        public Options withWorkers(int workers) {
            return new Options(maxAttempts, lease, firstRetry, workers);
        }
    }

    @FunctionalInterface
    public interface Handler<E extends Event> {
        void handle(Tx tx, Delivered<E> delivered) throws SQLException;
    }

    /**
     * @param subscription the subscriber that failed; null when the event is still
     *                     in its publisher's outbox
     */
    public record ParkedEvent(String module, UUID id, String type, String subscription, Instant occurredAt,
            int attempts, String error) {
    }

    public record SubscriptionStatus(String event, String subscription, long handled, long failed, int running,
            long waiting) {
    }

    /**
     * Counters are since this process started; undelivered counts the events in all
     * outboxes.
     */
    public record Status(String transport, long undelivered, List<SubscriptionStatus> subscriptions) {
    }

    private record Row(Message message, String traceParent, int attempts) {
    }

    private static final Logger LOG = LoggerFactory.getLogger(EventBus.class);
    private static final int BATCH = 20;
    private static final int RETRY_LIMIT_DAYS = 25; // must stay below the inbox retention
    private static final int INBOX_RETENTION_DAYS = 30;

    private final Db db;
    private final Clock clock;
    private final Options options;
    private final Transport transport;
    private final Map<String, Semaphore> wakeups = new ConcurrentHashMap<>();
    private final List<Subscription<?>> subscriptions = new ArrayList<>();
    private final List<Thread> workers = new ArrayList<>();
    private volatile boolean running;

    private EventBus(Db db, Clock clock, Options options, Transport transport) {
        this.db = db;
        this.clock = clock;
        this.options = options;
        this.transport = transport;
    }

    public static EventBus inProcess(Db db, Clock clock, Options options) {
        return new EventBus(db, clock, options, new InProcessTransport(db));
    }

    public static EventBus rabbitMq(Db db, Clock clock, Options options, String url, String exchange) {
        return new EventBus(db, clock, options, new RabbitMqTransport(db, url, exchange, options));
    }

    public void addModule(String schema) {
        wakeups.put(schema, new Semaphore(0));
    }

    public <E extends Event> void subscribe(String module, String name, Class<E> type, Handler<E> handler) {
        if (running) {
            throw new IllegalStateException("Subscribe before the event bus starts.");
        }
        if (subscriptions.stream().anyMatch(s -> s.name.equals(name))) {
            throw new IllegalArgumentException("There is already a subscription named " + name);
        }
        subscriptions.add(new Subscription<>(module, name, type, handler));
    }

    /**
     * Stores the event with the change it describes; it is delivered after the
     * commit.
     */
    public void publish(Tx tx, String module, Event event) throws SQLException {
        tx.update(
                "INSERT INTO " + module
                        + ".outbox (id, type, payload, occurred_at, trace_parent) VALUES (?, ?, ?::jsonb, ?, ?)",
                Ids.next(), event.getClass().getSimpleName(), Json.write(event), clock.instant(), Tracing.current());
        tx.afterCommit(() -> wakeups.get(module).release());
    }

    /** Publishes what the entity's changes caused. */
    public void publishFrom(Tx tx, String module, Entity entity) throws SQLException {
        for (Event event : entity.takeEvents()) {
            publish(tx, module, event);
        }
    }

    public synchronized void start() {
        running = true;
        transport.start(List.copyOf(subscriptions));
        for (String module : wakeups.keySet()) {
            for (int i = 0; i < options.workersPerModule(); i++) {
                workers.add(Thread.ofVirtual().name("events-" + module + "-" + i).start(() -> work(module)));
            }
        }
    }

    private void work(String module) {
        while (running) {
            try {
                while (running && deliverBatch(module) == BATCH) {
                    // Keep going while there is a backlog.
                }
            } catch (RuntimeException e) {
                LOG.warn("Event worker for {} failed; it will try again.", module, e);
            }
            try {
                // The time-out picks up retries and events left behind by another instance.
                wakeups.get(module).tryAcquire(1, TimeUnit.SECONDS);
                wakeups.get(module).drainPermits();
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** Claims and delivers one batch; returns its size. */
    public int deliverBatch(String module) {
        List<Row> rows = db.tx(tx -> tx.list("UPDATE " + module + ".outbox SET attempts = attempts + 1,"
                + " available_at = now() + make_interval(secs => ?) WHERE id IN (SELECT id FROM " + module
                + ".outbox WHERE processed_at IS NULL AND attempts < ? AND available_at <= now()"
                + " ORDER BY available_at, id LIMIT ? FOR UPDATE SKIP LOCKED)"
                + " RETURNING id, type, payload, occurred_at, trace_parent, attempts",
                rs -> new Row(new Message(Tx.uuid(rs, "id"), rs.getString("type"), rs.getString("payload"),
                        Tx.instant(rs, "occurred_at")), rs.getString("trace_parent"), rs.getInt("attempts")),
                (double) options.lease().toSeconds(), options.maxAttempts(), BATCH));
        boolean outageLogged = false;
        for (Row row : rows) {
            Message message = row.message();
            try (Tracing.Span span = Tracing.start(
                    "send " + message.type(), Tracing.Kind.PRODUCER, row.traceParent())) {
                try {
                    transport.send(message);
                    db.tx(tx -> tx.update("UPDATE " + module
                            + ".outbox SET processed_at = now(), last_error = NULL WHERE id = ?", message.id()));
                    Metrics.global().count("events.sent", Map.of("event", message.type()));
                } catch (Transport.Unavailable e) {
                    span.failed(e.getMessage());
                    if (!outageLogged) {
                        LOG.warn("Cannot send events from {} yet; they stay in the outbox: {}", module, e.getMessage());
                        outageLogged = true;
                    }
                    db.tx(tx -> tx.update("UPDATE " + module + ".outbox SET attempts = attempts - 1, last_error = ?,"
                            + " available_at = now() + interval '2 seconds' WHERE id = ?",
                            e.getMessage(), message.id()));
                } catch (RuntimeException e) {
                    span.failed(e.getMessage());
                    fail(module, row, e.getMessage());
                }
            }
        }
        return rows.size();
    }

    private void fail(String module, Row row, String error) {
        Message message = row.message();
        boolean parked = row.attempts() >= options.maxAttempts();
        // 1x, 2x, 4x ... the first delay, at most 5 minutes.
        double delay = parked ? 0
                : Math.min(300,
                        options.firstRetry().toMillis() / 1000.0 * (1L << Math.min(20, row.attempts() - 1)));
        db.tx(tx -> tx.update("UPDATE " + module + ".outbox SET last_error = ?,"
                + " available_at = now() + make_interval(secs => ?) WHERE id = ?", error, delay, message.id()));
        if (parked) {
            LOG.error("Event {} {} from {} is parked after {} attempts: {}",
                    message.type(), message.id(), module, row.attempts(), error);
        } else {
            LOG.warn("Event {} {} from {} failed attempt {}: {}",
                    message.type(), message.id(), module, row.attempts(), error);
        }
    }

    public Status status() {
        long undelivered = 0;
        for (String module : wakeups.keySet()) {
            undelivered += db.tx(tx -> tx.one("SELECT count(*) FROM " + module + ".outbox WHERE processed_at IS NULL",
                    rs -> rs.getLong(1))).orElseThrow();
        }
        return new Status(transport.name(), undelivered, subscriptions.stream()
                .map(s -> new SubscriptionStatus(s.typeName(), s.name, s.handled.sum(), s.failed.sum(),
                        s.running.get(), transport.waiting(s)))
                .toList());
    }

    public List<ParkedEvent> parked() {
        List<ParkedEvent> all = new ArrayList<>();
        for (String module : wakeups.keySet()) {
            all.addAll(db.tx(tx -> tx.list("SELECT id, type, occurred_at, attempts, last_error FROM " + module
                    + ".outbox WHERE processed_at IS NULL AND attempts >= ? AND available_at <= now()"
                    + " ORDER BY occurred_at LIMIT 100",
                    rs -> new ParkedEvent(module, Tx.uuid(rs, "id"), rs.getString("type"), null,
                            Tx.instant(rs, "occurred_at"), rs.getInt("attempts"), rs.getString("last_error")),
                    options.maxAttempts())));
            all.addAll(DeadLetters.list(db, module));
        }
        return all;
    }

    /**
     * Tries a parked event again: one from an outbox gets a fresh set of attempts,
     * a dead letter runs at once.
     * Subscribers that already handled it skip it. Not found when there is no such
     * event or it is too old.
     */
    public Result<UUID> retry(String module, UUID id) {
        ApiError notFound = ApiError.notFound("A parked event that can still be retried");
        if (!wakeups.containsKey(module)) {
            return Result.fail(notFound);
        }
        int updated = db.tx(tx -> tx.update("UPDATE " + module + ".outbox SET attempts = 0, available_at = now()"
                + " WHERE id = ? AND processed_at IS NULL AND attempts >= ? AND available_at <= now()"
                + " AND occurred_at > now() - make_interval(days => ?)", id, options.maxAttempts(), RETRY_LIMIT_DAYS));
        wakeups.get(module).release();
        List<DeadLetters.Stored> dead = DeadLetters.find(db, module, id, RETRY_LIMIT_DAYS);
        for (DeadLetters.Stored letter : dead) {
            Subscription<?> subscription = subscriptions.stream().filter(s -> s.name.equals(letter.subscription()))
                    .findFirst().orElse(null);
            if (subscription == null) {
                return Result.fail(ApiError.conflict("subscription_gone",
                        "The subscription " + letter.subscription() + " no longer exists."));
            }
            try {
                subscription.deliver(db, letter.message(), Tracing.current());
            } catch (RuntimeException e) {
                DeadLetters.store(db, subscription, letter.message(), 1, e.toString());
                return Result.fail(ApiError.conflict("still_failing",
                        letter.subscription() + " still fails: " + e));
            }
        }
        return updated == 1 || !dead.isEmpty() ? Result.ok(id) : Result.fail(notFound);
    }

    /** Removes delivered events after a week and inbox rows after a month. */
    public void purge() {
        for (String module : wakeups.keySet()) {
            db.tx(tx -> tx.update("DELETE FROM " + module + ".outbox WHERE processed_at < now() - interval '7 days'"));
            db.tx(tx -> tx.update("DELETE FROM " + module
                    + ".inbox WHERE processed_at < now() - make_interval(days => ?)", INBOX_RETENTION_DAYS));
        }
    }

    /** Lets deliveries in progress finish for a few seconds, then stops. */
    @Override
    public synchronized void close() {
        running = false;
        wakeups.values().forEach(w -> w.release(options.workersPerModule()));
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        for (Thread worker : workers) {
            try {
                if (!worker.join(Duration.ofNanos(Math.max(1, deadline - System.nanoTime())))) {
                    worker.interrupt();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        workers.clear();
        transport.close();
    }
}
