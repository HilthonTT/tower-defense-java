package com.hilthongames.towerdefense.backend.common.events;

import com.hilthongames.towerdefense.backend.common.db.Db;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Delivery;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Handles what RabbitMQ delivers to one subscription's queue: retries a failing
 * subscriber a few times, then stores the event as a dead letter.
 */
final class RabbitMqReceiver {
    private static final Logger LOG = LoggerFactory.getLogger(RabbitMqTransport.class);
    private static final int REQUEUE_PAUSE_MILLIS = 2_000;

    private final Db db;
    private final int attempts;
    private final Duration firstRetry;
    private final BooleanSupplier closed;
    /** Deliveries between their arrival and their ack, nack or abandonment. */
    private final AtomicInteger inFlight = new AtomicInteger();

    RabbitMqReceiver(Db db, int attempts, Duration firstRetry, BooleanSupplier closed) {
        this.db = db;
        this.attempts = attempts;
        this.firstRetry = firstRetry;
        this.closed = closed;
    }

    int inFlight() {
        return inFlight.get();
    }

    void receive(Channel channel, Subscription<?> subscription, Delivery delivery) {
        long tag = delivery.getEnvelope().getDeliveryTag();
        inFlight.incrementAndGet();
        try {
            boolean settled;
            if (closed.getAsBoolean()) {
                settled = false; // Shutting down: leave it to another copy of the backend.
            } else {
                try {
                    settled = handle(subscription, delivery);
                } catch (RuntimeException e) {
                    LOG.warn("{} could not settle a delivery; RabbitMQ will offer it again: {}",
                            subscription.name, e.toString());
                    Thread.sleep(REQUEUE_PAUSE_MILLIS);
                    settled = false;
                }
            }
            // Deliveries of one channel are settled from several threads.
            synchronized (channel) {
                if (settled) {
                    channel.basicAck(tag, false);
                } else {
                    channel.basicNack(tag, false, true);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            // The connection is gone. RabbitMQ delivers the event again and the inbox skips
            // it if it was handled.
            LOG.info("{} lost its connection while handling an event", subscription.name);
        } finally {
            inFlight.decrementAndGet();
        }
    }

    /** True when the event was handled or stored as a dead letter. */
    private boolean handle(Subscription<?> subscription, Delivery delivery) throws InterruptedException {
        AMQP.BasicProperties properties = delivery.getProperties();
        Message message;
        String traceParent;
        try {
            Map<String, Object> headers = properties.getHeaders();
            message = new Message(UUID.fromString(properties.getMessageId()), properties.getType(),
                    new String(delivery.getBody(), StandardCharsets.UTF_8),
                    Instant.parse(headers.get("occurredAt").toString()));
            Object header = headers.get("traceparent");
            traceParent = header == null ? null : header.toString();
        } catch (RuntimeException e) {
            LOG.error("{} dropped a message that this backend did not write: {}", subscription.name, e.toString());
            return true;
        }
        for (int attempt = 1;; attempt++) {
            try {
                subscription.deliver(db, message, traceParent);
                return true;
            } catch (RuntimeException e) {
                if (closed.getAsBoolean()) {
                    return false;
                }
                if (attempt >= attempts) {
                    DeadLetters.store(db, subscription, message, attempt, e.toString());
                    LOG.error("{} gave up on {} {} after {} attempts", subscription.name, message.type(), message.id(),
                            attempt, e);
                    return true;
                }
                LOG.warn("{} failed attempt {} for {} {}: {}", subscription.name, attempt, message.type(),
                        message.id(), e.toString());
                Thread.sleep(firstRetry.multipliedBy(1L << (attempt - 1)));
            }
        }
    }
}
