package com.hilthongames.towerdefense.backend.common.events;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.telemetry.Tracing;

/**
 * Calls the subscribers directly. Needs nothing but PostgreSQL, also with
 * several copies of the backend.
 */
final class InProcessTransport implements Transport {
    private final Db db;
    private volatile Map<String, List<Subscription<?>>> byType = Map.of();

    InProcessTransport(Db db) {
        this.db = db;
    }

    @Override
    public String name() {
        return "in-process";
    }

    @Override
    public void start(List<Subscription<?>> subscriptions) {
        byType = subscriptions.stream().collect(Collectors.groupingBy(Subscription::typeName));
    }

    @Override
    public void send(Message message) {
        List<String> errors = new ArrayList<>();
        List<RuntimeException> causes = new ArrayList<>();

        for (Subscription<?> subscription : byType.getOrDefault(message.type(), List.of())) {
            try {
                subscription.deliver(db, message, Tracing.current());
            } catch (RuntimeException e) {
                errors.add(subscription.name + ": " + e);
                causes.add(e);
            }
        }

        if (!errors.isEmpty()) {
            IllegalStateException failure = new IllegalStateException(String.join("; ", errors));
            causes.forEach(failure::addSuppressed);
            throw failure;
        }
    }

    @Override
    public long waiting(Subscription<?> subscription) {
        return 0;
    }

    @Override
    public void close() {
        // Nothing to release
    }
}
