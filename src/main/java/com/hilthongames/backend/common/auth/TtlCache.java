package com.hilthongames.backend.common.auth;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Remembers values for a short time in this process. */
public final class TtlCache<K, V> {
    private record Entry<V>(V value, long expiresAt) {
    }

    private static final int SWEEP_ABOVE = 10_000;

    private final Map<K, Entry<V>> entries = new ConcurrentHashMap<>();
    private final long ttl;

    public TtlCache(final Duration ttl) {
        this.ttl = ttl.toNanos();
    }

    public Optional<V> get(final K key) {
        final Entry<V> entry = entries.get(key);

        if (entry == null || System.nanoTime() - entry.expiresAt() >= 0) {
            return Optional.empty();
        }

        return Optional.of(entry.value());
    }

    public void put(final K key, final V value) {
        final long now = System.nanoTime();
        if (entries.size() > SWEEP_ABOVE) {
            entries.values().removeIf(entry -> now - entry.expiresAt() >= 0);
        }
        entries.put(key, new Entry<>(value, now + ttl));
    }

    public void remove(final K key) {
        entries.remove(key);
    }
}
