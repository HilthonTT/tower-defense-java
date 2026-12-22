package com.hilthongames.towerdefense.backend.common.events;

import com.hilthongames.towerdefense.backend.common.telemetry.Metrics;
import com.hilthongames.towerdefense.backend.common.telemetry.Tracing;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Moves events from an outbox to the transport: claims a batch under a lease,
 * sends each event and records the outcome.
 */
final class OutboxRelay {
    static final int BATCH = 20;

    /** What one batch did. */
    record Batch(int claimed, boolean transportDown) {
    }

    private static final Logger LOG = LoggerFactory.getLogger(EventBus.class);
    private static final double MAX_DELAY_SECONDS = 300;

    private final Outbox outbox;
    private final Transport transport;
    private final EventBus.Options options;
    /** Modules whose last send found the transport down, so an outage is logged once. */
    private final Set<String> outages = ConcurrentHashMap.newKeySet();

    OutboxRelay(Outbox outbox, Transport transport, EventBus.Options options) {
        this.outbox = outbox;
        this.transport = transport;
        this.options = options;
    }

    Batch deliver(String module) {
        // Sends start only during the first three quarters of the lease: after it
        // ends another worker may claim the same rows and send them as well.
        long sendUntil = System.nanoTime() + options.lease().toNanos() / 4 * 3;
        List<Outbox.Row> rows = outbox.claim(module, BATCH, options.lease(), options.maxAttempts());
        for (int i = 0; i < rows.size(); i++) {
            if (System.nanoTime() - sendUntil > 0) {
                LOG.warn("The lease on {} events from {} ran out before they were sent; they are sent again later",
                        rows.size() - i, module);
                // They were never tried, so this must not bring them closer to being parked.
                outbox.giveBack(module, rows.subList(i, rows.size()), "The lease ran out before it was sent.");
                break;
            }
            try {
                send(module, rows.get(i));
            } catch (Transport.Unavailable e) {
                if (outages.add(module)) {
                    LOG.warn("Cannot send events from {} yet; they stay in the outbox: {}", module, e.getMessage());
                }
                // The transport is down for the rest of the batch too.
                outbox.giveBack(module, rows.subList(i, rows.size()), e.getMessage());
                return new Batch(rows.size(), true);
            }
        }
        return new Batch(rows.size(), false);
    }

    private void send(String module, Outbox.Row row) {
        Message message = row.message();
        try (Tracing.Span span = Tracing.start("send " + message.type(), Tracing.Kind.PRODUCER, row.traceParent())) {
            try {
                transport.send(message);
            } catch (Transport.Unavailable e) {
                span.failed(e.getMessage());
                throw e;
            } catch (RuntimeException e) {
                span.failed(e.toString());
                fail(module, row, e.toString());
                return;
            }
            if (outages.remove(module)) {
                LOG.info("Sending events from {} again", module);
            }
            // A failure here is not the event's fault: it propagates, and the event is
            // sent again once its lease ends.
            outbox.markSent(module, message.id());
            Metrics.global().count("events.sent", Map.of("event", message.type()));
        }
    }

    private void fail(String module, Outbox.Row row, String error) {
        Message message = row.message();
        boolean parked = row.attempts() >= options.maxAttempts();
        outbox.retryLater(module, message.id(), error, parked ? 0 : delaySeconds(row.attempts()));
        if (parked) {
            LOG.error("Event {} {} from {} is parked after {} attempts: {}",
                    message.type(), message.id(), module, row.attempts(), error);
        } else {
            LOG.warn("Event {} {} from {} failed attempt {}: {}",
                    message.type(), message.id(), module, row.attempts(), error);
        }
    }

    /** 1x, 2x, 4x ... the first delay, at most 5 minutes. */
    double delaySeconds(int attempt) {
        double first = options.firstRetry().toMillis() / 1000.0;
        return Math.min(MAX_DELAY_SECONDS, first * (1L << Math.min(20, Math.max(0, attempt - 1))));
    }
}
