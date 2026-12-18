package com.hilthongames.towerdefense.backend.common.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.db.Migrator;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;

/** Needs a PostgreSQL database; see the README. Uses a schema of its own. */
@EnabledIfEnvironmentVariable(named = "TEST_DATABASE_URL", matches = ".+")
class EventBusTest {
    private static final String SCHEMA = "event_bus_test";

    record Happened(String what) implements Event {
    }

    private Db db;
    private EventBus bus;
    private boolean broken = true;

    @BeforeEach
    void connect() {
        PGSimpleDataSource source = new PGSimpleDataSource();
        source.setUrl(System.getenv("TEST_DATABASE_URL"));
        source.setUser(System.getenv().getOrDefault("TEST_DATABASE_USER", "game"));
        source.setPassword(System.getenv().getOrDefault("TEST_DATABASE_PASSWORD", "game"));
        db = new Db(source);
        new Migrator(db).migrate(SCHEMA, List.of());
        db.tx(tx -> tx.update("TRUNCATE event_bus_test.outbox, event_bus_test.inbox, event_bus_test.dead_letters"));
        bus = EventBus.inProcess(db, Clock.systemUTC(), EventBus.Options.DEFAULT);
        bus.addModule(SCHEMA);
    }

    private void subscribe(String name, boolean mayBreak) {
        bus.subscribe(SCHEMA, name, Happened.class, (tx, delivered) -> {
            if (mayBreak && broken) {
                throw new IllegalStateException("broken");
            }
        });
    }

    private long handled(String subscription) {
        return bus.status().subscriptions().stream().filter(s -> s.subscription().equals(subscription))
                .findFirst().orElseThrow().handled();
    }

    @Test
    void anEventThatIsDeliveredAgainCountsOnce() {
        Subscription<Happened> works = new Subscription<>(SCHEMA, "works", Happened.class, (tx, delivered) -> {
        });
        Message message = new Message(UUID.randomUUID(), "Happened", "{\"what\":\"x\"}", Instant.now());
        works.deliver(db, message, null);
        works.deliver(db, message, null);
        assertEquals(1, works.handled.sum());
    }

    @Test
    void aRetryReachesEverySubscriberAlsoAfterOneThatFails() {
        subscribe("breaks", true);
        subscribe("works", false);
        Message message = new Message(UUID.randomUUID(), "Happened", "{\"what\":\"x\"}", Instant.now());
        for (String name : List.of("breaks", "gone", "works")) {
            DeadLetters.store(db, new Subscription<>(SCHEMA, name, Happened.class, null), message, 1, "failed");
        }

        assertInstanceOf(Result.Failure.class, bus.retry(SCHEMA, message.id()));
        assertEquals(1, handled("works"));
        assertEquals(List.of("breaks", "gone"),
                bus.parked().stream().map(EventBus.ParkedEvent::subscription).sorted().toList());

        broken = false;
        bus.retry(SCHEMA, message.id());
        assertEquals(List.of("gone"), bus.parked().stream().map(EventBus.ParkedEvent::subscription).toList());
    }
}
