package com.hilthongames.towerdefense.backend.common.events;

import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.telemetry.Tracing;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.BuiltinExchangeType;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.Recoverable;
import com.rabbitmq.client.RecoveryListener;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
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
    private static final Duration STOP_WAIT = Duration.ofSeconds(5);

    /** A channel that consumes one subscription's queue. */
    private record Consumer(Channel channel, String tag) {
    }

    private final String url;
    private final String exchange;
    private final RabbitMqReceiver receiver;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    /**
     * A channel may serve one publisher at a time, so each takes one and puts it
     * back.
     */
    private final ConcurrentLinkedQueue<Channel> publishChannels = new ConcurrentLinkedQueue<>();
    private final List<Consumer> consumers = new CopyOnWriteArrayList<>();
    private volatile List<Subscription<?>> subscriptions = List.of();
    private volatile Connection connection;
    /** True from a reconnect until every queue is back: RabbitMQ drops an event that no queue wants. */
    private volatile boolean recovering;
    private volatile boolean closed;

    RabbitMqTransport(Db db, String url, String exchange, EventBus.Options options) {
        this.url = url;
        this.exchange = exchange;
        this.receiver = new RabbitMqReceiver(db, Math.min(MAX_ATTEMPTS, options.maxAttempts()),
                options.firstRetry(), () -> closed);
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
        ((Recoverable) opened).addRecoveryListener(new RecoveryListener() {
            @Override
            public void handleRecoveryStarted(Recoverable lost) {
                recovering = true;
            }

            @Override
            public void handleRecovery(Recoverable restored) {
                recovering = false;
            }
        });
        try {
            // Stays open: after a lost connection the client uses this same channel to declare
            // everything again, which matters when RabbitMQ comes back empty.
            Channel setup = opened.createChannel();
            setup.exchangeDeclare(exchange, BuiltinExchangeType.TOPIC, true);
            for (Subscription<?> subscription : subscriptions) {
                setup.queueDeclare(subscription.name, true, false, false, null);
                setup.queueBind(subscription.name, exchange, subscription.typeName());
            }
            for (Subscription<?> subscription : subscriptions) {
                Channel channel = opened.createChannel();
                channel.basicQos(CONCURRENCY);
                String tag = channel.basicConsume(subscription.name, false,
                        (consumerTag, delivery) -> dispatch(() -> receiver.receive(channel, subscription, delivery)),
                        consumerTag -> {
                        });
                consumers.add(new Consumer(channel, tag));
            }
        } catch (Exception e) {
            consumers.clear();
            opened.abort();
            throw e;
        }
        connection = opened;
        if (closed) {
            disconnect();
        }
    }

    private void dispatch(Runnable task) {
        try {
            executor.execute(task);
        } catch (RejectedExecutionException e) {
            // Shutting down; the unacknowledged delivery goes back to its queue.
        }
    }

    @Override
    public void send(Message message) {
        Connection current = connection;
        if (current == null || recovering) {
            throw new Unavailable("RabbitMQ is not connected.", null);
        }
        Map<String, Object> headers = new HashMap<>();
        headers.put("occurredAt", message.occurredAt().toString());
        String traceParent = Tracing.current();
        if (traceParent != null) {
            headers.put("traceparent", traceParent);
        }
        AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                .deliveryMode(2).contentType("application/json")
                .messageId(message.id().toString()).type(message.type()).headers(headers).build();
        Channel channel = null;
        try {
            channel = publishChannel(current);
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

    /** A pooled channel of the current connection, or a new one. */
    private Channel publishChannel(Connection current) throws IOException {
        for (Channel pooled; (pooled = publishChannels.poll()) != null;) {
            if (pooled.isOpen() && pooled.getConnection() == current) {
                return pooled;
            }
            abort(pooled); // Left over from a connection that is gone.
        }
        Channel channel = current.createChannel();
        if (channel == null) {
            throw new IOException("RabbitMQ has no channel left on this connection");
        }
        channel.confirmSelect();
        return channel;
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
        // No new deliveries; those already received are settled or handed back.
        for (Consumer consumer : consumers) {
            try {
                synchronized (consumer.channel()) {
                    consumer.channel().basicCancel(consumer.tag());
                }
            } catch (IOException | RuntimeException e) {
                // The connection is gone, and with it the consumer.
            }
        }
        long deadline = System.nanoTime() + STOP_WAIT.toNanos();
        while (receiver.inFlight() > 0 && System.nanoTime() < deadline) {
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
        consumers.clear();
        Channel channel;
        while ((channel = publishChannels.poll()) != null) {
            abort(channel);
        }
        if (current != null) {
            current.abort(2_000);
        }
    }
}
