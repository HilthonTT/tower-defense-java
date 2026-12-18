package com.hilthongames.towerdefense.backend.common.events;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;

import com.hilthongames.towerdefense.backend.common.Json;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.telemetry.Metrics;
import com.hilthongames.towerdefense.backend.common.telemetry.Tracing;

/** One subscriber of one event type, with its counters since the start. */
final class Subscription<E extends Event> {
    final String module;
    final String name;
    final Class<E> type;
    final LongAdder handled = new LongAdder();
    final LongAdder failed = new LongAdder();
    final AtomicInteger running = new AtomicInteger();
    private final EventBus.Handler<E> handler;

    Subscription(final String module, final String name, Class<E> type, EventBus.Handler<E> handler) {
        this.module = module;
        this.name = name;
        this.type = type;
        this.handler = handler;
    }

    String typeName() {
        return type.getSimpleName();
    }

    /**
     * Runs the handler once per event, in one transaction with the inbox row that
     * remembers it.
     */
    void deliver(Db db, Message message, String traceParent) {
        running.incrementAndGet();

        try (Tracing.Span span = Tracing.start("consume " + name, Tracing.Kind.CONSUMER, traceParent)
                .with("messaging.message.id", message.id().toString())) {
            try {
                E event = Json.readEvent(message.payload(), type);
                boolean first = db.tx(tx -> {
                    int claimed = tx.update("INSERT INTO " + module
                            + ".inbox (event_id, subscription) VALUES (?, ?) ON CONFLICT DO NOTHING",
                            message.id(), name);
                    if (claimed == 1) {
                        handler.handle(tx, new Delivered<>(message.id(), message.occurredAt(), event));
                    }
                    // Present only when someone retries an event that had failed for good.
                    tx.update("DELETE FROM " + module + ".dead_letters WHERE event_id = ? AND subscription = ?",
                            message.id(), name);
                    return claimed == 1;
                });
                // When one subscriber fails, the others get the event again and skip it.
                if (first) {
                    handled.increment();
                    Metrics.global().count("events.handled", Map.of("subscription", name));
                }
            } catch (RuntimeException e) {
                span.failed(e.toString());
                failed.increment();
                Metrics.global().count("events.failed", Map.of("subscription", name));
                throw e;
            }
        } finally {
            running.decrementAndGet();
        }
    }
}
