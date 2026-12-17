package com.hilthongames.towerdefense.backend.common.events;

import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.telemetry.Tracing;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.BuiltinExchangeType;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.Delivery;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sends events through RabbitMQ: one durable queue per subscription, so a slow
 * subscriber does not hold up the
 * others and the work spreads over every copy of the backend. A delivery that
 * keeps failing is stored in the
 * module's dead_letters table, where the admin endpoints show it and can retry
 * it.
 */
final class RabbitMqTransport implements Transport {
    private static final Logger LOG = LoggerFactory.getLogger(RabbitMqTransport.class);
    private static final int CONCURRENCY = 4;
    private static final int MAX_ATTEMPTS = 5;
    private static final int RECONNECT_MILLIS = 2_000;
    private static final int CONFIRM_MILLIS = 10_000;

    private final Db db;
    private final String url;
    private final String exchange;
    private final int attempts;
    private final Duration firstRetry;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    /**
     * A channel may serve one publisher at a time, so each takes one and puts it
     * back.
     */
    private final ConcurrentLinkedQueue<Channel> publishChannels = new ConcurrentLinkedQueue<>();
    private volatile List<Subscription<?>> subscriptions = List.of();
    private volatile Connection connection;
    private volatile boolean closed;

    RabbitMqTransport(Db db, String url, String exchange, EventBus.Options options) {
        this.db = db;
        this.url = url;
        this.exchange = exchange;
        this.attempts = Math.min(MAX_ATTEMPTS, options.maxAttempts());
        this.firstRetry = options.firstRetry();
    }

    @Override
    public String name() {
        return "rabbitmq";
    }

    /**
     * Connects in the background, so the backend also starts while RabbitMQ is
     * down.
     */
    @Override
    public void start(List<Subscription<?>> all) {
        subscriptions = all;
        executor.execute(() -> {
            while (!closed) {
                try {
                    connect();
                    LOG.info("Connected to RabbitMQ with {} subscriptions", all.size());
                    return;
                } catch (Exception e) {
                    LOG.warn("RabbitMQ cannot be reached; trying again in 2 seconds: {}", e.toString());
                    disconnect();
                    try {
                        Thread.sleep(RECONNECT_MILLIS);
                    } catch (InterruptedException interrupted) {
                        return;
                    }
                }
            }
        });
    }

    private void connect() throws Exception {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setUri(url);
        if (factory.getVirtualHost().isEmpty()) {
            factory.setVirtualHost("/"); // "amqp://host:5672/" would otherwise name an empty one
        }
        // After a lost connection the client reconnects and consumes again by itself.
        factory.setAutomaticRecoveryEnabled(true);
        factory.setNetworkRecoveryInterval(RECONNECT_MILLIS);
        factory.setSharedExecutor(executor);
        Connection opened = factory.newConnection("game-backend");
        try {
            Channel setup = opened.createChannel();
            setup.exchangeDeclare(exchange, BuiltinExchangeType.TOPIC, true);
            for (Subscription<?> subscription : subscriptions) {
                setup.queueDeclare(subscription.name, true, false, false, null);
                setup.queueBind(subscription.name, exchange, subscription.typeName());
            }
            setup.close();
            for (Subscription<?> subscription : subscriptions) {
                Channel channel = opened.createChannel();
                channel.basicQos(CONCURRENCY);
                channel.basicConsume(subscription.name, false,
                        (tag, delivery) -> executor.execute(() -> receive(channel, subscription, delivery)),
                        tag -> {
                        });
            }
        } catch (Exception e) {
            opened.abort();
            throw e;
        }
        connection = opened;
        if (closed) {
            disconnect();
        }
    }

    @Override
    public void send(Message message) {
        Connection current = connection;
        if (current == null) {
            throw new Unavailable("RabbitMQ is not connected.", null);
        }
        Map<String, Object> headers = new HashMap<>();
        headers.put("occurredAt", message.occurredAt().toString());
        headers.put("traceparent", Tracing.current());
        AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                .deliveryMode(2).contentType("application/json")
                .messageId(message.id().toString()).type(message.type()).headers(headers).build();
        Channel channel = null;
        try {
            channel = publishChannels.poll();
            if (channel == null) {
                channel = current.createChannel();
                channel.confirmSelect();
            }
            channel.basicPublish(exchange, message.type(), properties,
                    message.payload().getBytes(StandardCharsets.UTF_8));
            channel.waitForConfirmsOrDie(CONFIRM_MILLIS);
            publishChannels.offer(channel);
        } catch (IOException | TimeoutException | RuntimeException e) {
            abort(channel);
            throw new Unavailable("RabbitMQ did not confirm the event: " + e, e);
        } catch (InterruptedException e) {
            abort(channel);
            Thread.currentThread().interrupt();
            throw new Unavailable("Stopped while sending", e);
        }
    }

    private static void abort(Channel channel) {
        if (channel != null) {
            try {
                channel.abort();
            } catch (IOException | RuntimeException e) {
                // It is unusable either way.
            }
        }
    }

    private void receive(Channel channel, Subscription<?> subscription, Delivery delivery) {
        long tag = delivery.getEnvelope().getDeliveryTag();
        try {
            boolean settled;
            try {
                settled = handle(subscription, delivery);
            } catch (RuntimeException e) {
                LOG.warn("{} could not settle a delivery; RabbitMQ will offer it again: {}",
                        subscription.name, e.toString());
                Thread.sleep(RECONNECT_MILLIS);
                settled = false;
            }
            if (settled) {
                channel.basicAck(tag, false);
            } else {
                channel.basicNack(tag, false, true);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            // The connection is gone. RabbitMQ delivers the event again and the inbox skips
            // it if it was handled.
            LOG.info("{} lost its connection while handling an event", subscription.name);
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
            traceParent = headers.get("traceparent") == null ? null : headers.get("traceparent").toString();
        } catch (RuntimeException e) {
            LOG.error("{} dropped a message that this backend did not write: {}", subscription.name, e.toString());
            return true;
        }
        for (int attempt = 1;; attempt++) {
            try {
                subscription.deliver(db, message, traceParent);
                return true;
            } catch (RuntimeException e) {
                if (closed) {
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

    @Override
    public long waiting(Subscription<?> subscription) {
        Connection current = connection;
        if (current == null || !current.isOpen()) {
            return 0;
        }
        try (Channel channel = current.createChannel()) {
            return channel.messageCount(subscription.name);
        } catch (IOException | TimeoutException | RuntimeException e) {
            return 0;
        }
    }

    /** Events in progress finish first; the rest stay in their queues. */
    @Override
    public void close() {
        closed = true;
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (subscriptions.stream().anyMatch(s -> s.running.get() > 0) && System.nanoTime() < deadline) {
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        disconnect();
        executor.shutdownNow();
    }

    private void disconnect() {
        Connection current = connection;
        connection = null;
        publishChannels.clear();
        if (current != null) {
            current.abort(2_000);
        }
    }
}
