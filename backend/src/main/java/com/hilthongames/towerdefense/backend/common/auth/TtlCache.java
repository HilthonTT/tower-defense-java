package com.hilthongames.towerdefense.backend.common.auth;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

/** Remembers values for a short time in this process. */
public final class TtlCache<K, V> {
    private record Entry<V>(V value, long expiresAt) {
    }

    private static final int SWEEP_ABOVE = 10_000;

    private final Map<K, Entry<V>> entries = new ConcurrentHashMap<>();
    /** Goes up with every {@link #remove}, so a value that was being loaded meanwhile is not kept. */
    private final AtomicLong removals = new AtomicLong();
    private final AtomicLong lastSweep = new AtomicLong(System.nanoTime());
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

    /**
     * The remembered value, or else what the loader finds. A value that was removed
     * while it was loading may be out of date, so it is returned but not remembered.
     */
    public Optional<V> get(final K key, final Function<? super K, Optional<V>> loader) {
        final Optional<V> known = get(key);
        if (known.isPresent()) {
            return known;
        }
        final long before = removals.get();
        final Optional<V> loaded = loader.apply(key);
        loaded.ifPresent(value -> {
            put(key, value);
            // Checked after the put: a later removal takes the value out itself.
            if (removals.get() != before) {
                entries.remove(key);
            }
        });
        return loaded;
    }

    public void put(final K key, final V value) {
        final long now = System.nanoTime();
        // At most one sweep per time-to-live, so a full cache does not make every put scan the whole map.
        long swept = lastSweep.get();
        if (entries.size() > SWEEP_ABOVE && now - swept >= ttl && lastSweep.compareAndSet(swept, now)) {
            entries.values().removeIf(entry -> now - entry.expiresAt() >= 0);
        }
        entries.put(key, new Entry<>(value, now + ttl));
    }

    public void remove(final K key) {
        removals.incrementAndGet();
        entries.remove(key);
    }
}
