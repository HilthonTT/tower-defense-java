package com.hilthongames.towerdefense.backend.common.events;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Entity;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.db.Tx;
import com.hilthongames.towerdefense.backend.common.telemetry.Tracing;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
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

    private static final Logger LOG = LoggerFactory.getLogger(EventBus.class);
    private static final int RETRY_LIMIT_DAYS = 25; // must stay below the inbox retention
    private static final int INBOX_RETENTION_DAYS = 30;
    private static final int SENT_RETENTION_DAYS = 7;
    private static final Duration STOP_WAIT = Duration.ofSeconds(5);

    private final Db db;
    private final Clock clock;
    private final Options options;
    private final Transport transport;
    private final Outbox outbox;
    private final OutboxRelay relay;
    private final Map<String, Semaphore> wakeups = new ConcurrentHashMap<>();
    private final List<Subscription<?>> subscriptions = new CopyOnWriteArrayList<>();
    private final List<Thread> workers = new ArrayList<>();
    private boolean started;
    private volatile boolean running;

    private EventBus(Db db, Clock clock, Options options, Transport transport) {
        this.db = db;
        this.clock = clock;
        this.options = options;
        this.transport = transport;
        this.outbox = new Outbox(db);
        this.relay = new OutboxRelay(outbox, transport, options);
    }

    public static EventBus inProcess(Db db, Clock clock, Options options) {
        return new EventBus(db, clock, options, new InProcessTransport(db));
    }

    public static EventBus rabbitMq(Db db, Clock clock, Options options, String url, String exchange) {
        return new EventBus(db, clock, options, new RabbitMqTransport(db, url, exchange, options));
    }

    public synchronized void addModule(String schema) {
        if (started) {
            throw new IllegalStateException("Add modules before the event bus starts.");
        }
        wakeups.putIfAbsent(schema, new Semaphore(0));
    }

    public synchronized <E extends Event> void subscribe(String module, String name, Class<E> type,
            Handler<E> handler) {
        if (started) {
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
        Semaphore wakeup = wakeup(module);
        Outbox.insert(tx, module, event, clock.instant());
        tx.afterCommit(wakeup::release);
    }

    /** Publishes what the entity's changes caused. */
    public void publishFrom(Tx tx, String module, Entity entity) throws SQLException {
        for (Event event : entity.takeEvents()) {
            publish(tx, module, event);
        }
    }

    public synchronized void start() {
        if (started) {
            throw new IllegalStateException("The event bus has already started.");
        }
        started = true;
        running = true;
        transport.start(List.copyOf(subscriptions));
        for (String module : wakeups.keySet()) {
            for (int i = 0; i < options.workersPerModule(); i++) {
                workers.add(Thread.ofVirtual().name("events-" + module + "-" + i).start(() -> work(module)));
            }
        }
    }

    private void work(String module) {
        Semaphore wakeup = wakeups.get(module);
        while (running) {
            try {
                OutboxRelay.Batch batch;
                do {
                    batch = relay.deliver(module);
                    // Keep going while there is a backlog, unless the transport is down.
                } while (running && batch.claimed() == OutboxRelay.BATCH && !batch.transportDown());
            } catch (RuntimeException e) {
                LOG.warn("Event worker for {} failed; it will try again.", module, e);
            }
            try {
                // The time-out picks up retries and events left behind by another instance.
                wakeup.tryAcquire(1, TimeUnit.SECONDS);
                wakeup.drainPermits();
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** Claims and delivers one batch; returns its size. */
    public int deliverBatch(String module) {
        wakeup(module);
        return relay.deliver(module).claimed();
    }

    public Status status() {
        long undelivered = 0;
        for (String module : wakeups.keySet()) {
            undelivered += outbox.undelivered(module);
        }
        return new Status(transport.name(), undelivered, subscriptions.stream()
                .map(s -> new SubscriptionStatus(s.typeName(), s.name, s.handled.sum(), s.failed.sum(),
                        s.running.get(), transport.waiting(s)))
                .toList());
    }

    public List<ParkedEvent> parked() {
        List<ParkedEvent> all = new ArrayList<>();
        for (String module : wakeups.keySet()) {
            all.addAll(outbox.parked(module, options.maxAttempts()));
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
        Semaphore wakeup = wakeups.get(module);
        if (wakeup == null) {
            return Result.fail(notFound);
        }
        boolean rearmed = outbox.rearm(module, id, options.maxAttempts(), RETRY_LIMIT_DAYS);
        if (rearmed) {
            wakeup.release();
        }
        List<DeadLetters.Stored> dead = DeadLetters.find(db, module, id, RETRY_LIMIT_DAYS);
        // Every subscriber gets its turn, also after one that still fails.
        List<ApiError> errors = dead.stream().map(this::redeliver).flatMap(Optional::stream).toList();
        if (!errors.isEmpty()) {
            return Result.fail(errors.getFirst());
        }
        return rearmed || !dead.isEmpty() ? Result.ok(id) : Result.fail(notFound);
    }

    /** Empty when the subscriber handled the dead letter; otherwise why it could not. */
    private Optional<ApiError> redeliver(DeadLetters.Stored letter) {
        Subscription<?> subscription = subscriptions.stream().filter(s -> s.name.equals(letter.subscription()))
                .findFirst().orElse(null);
        if (subscription == null) {
            return Optional.of(ApiError.conflict("subscription_gone",
                    "The subscription " + letter.subscription() + " no longer exists."));
        }
        try {
            subscription.deliver(db, letter.message(), Tracing.current());
            return Optional.empty();
        } catch (RuntimeException e) {
            DeadLetters.store(db, subscription, letter.message(), 1, e.toString());
            return Optional.of(ApiError.conflict("still_failing", letter.subscription() + " still fails: " + e));
        }
    }

    /** Removes delivered events after a week and inbox rows after a month. */
    public void purge() {
        for (String module : wakeups.keySet()) {
            outbox.purge(module, SENT_RETENTION_DAYS, INBOX_RETENTION_DAYS);
        }
    }

    /** Lets deliveries in progress finish for a few seconds, then stops. */
    @Override
    public synchronized void close() {
        running = false;
        try {
            wakeups.values().forEach(w -> w.release(options.workersPerModule()));
            long deadline = System.nanoTime() + STOP_WAIT.toNanos();
            for (Thread worker : workers) {
                if (!worker.join(Duration.ofNanos(Math.max(1, deadline - System.nanoTime())))) {
                    worker.interrupt();
                }
            }
            for (Thread worker : workers) {
                // An interrupted worker stops at its next blocking call.
                worker.join(Duration.ofSeconds(1));
            }
        } catch (InterruptedException e) {
            workers.forEach(Thread::interrupt);
            Thread.currentThread().interrupt();
        } finally {
            workers.clear();
            // The transport closes even when the workers did not stop in time.
            transport.close();
        }
    }

    private Semaphore wakeup(String module) {
        Semaphore wakeup = wakeups.get(module);
        if (wakeup == null) {
            throw new IllegalArgumentException("Unknown module " + module + "; call addModule first.");
        }
        return wakeup;
    }
}
