package com.hilthongames.towerdefense.backend.common.events;

import java.util.List;

interface Transport extends AutoCloseable {
    String name();

    void start(List<Subscription<?>> subscriptions);

    /**
     * Returns when the event is safe: handled by every subscriber, or stored by the
     * broker. Any exception
     * keeps the event in the outbox for another attempt.
     */
    void send(Message message);

    /** Events waiting for one subscription inside the transport. */
    long waiting(Subscription<?> subscription);

    @Override
    void close();

    /**
     * The transport itself is down. The event is not to blame, so this does not use
     * up an attempt.
     */
    final class Unavailable extends RuntimeException {
        Unavailable(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
