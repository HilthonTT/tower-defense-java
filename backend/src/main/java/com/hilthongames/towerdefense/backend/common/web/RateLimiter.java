package com.hilthongames.towerdefense.backend.common.web;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Allows a number of calls per key in each time window. Counts in this process
 * only.
 */
public final class RateLimiter {
    private record Window(long start, int calls) {
    }

    private static final int SWEEP_ABOVE = 10_000;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicLong lastSweep = new AtomicLong(System.nanoTime());
    private final int limit;
    private final long length;

    public RateLimiter(final int limit, final Duration window) {
        this.limit = limit;
        this.length = window.toNanos();
    }

    /** Returns 0 when the call is allowed, otherwise the seconds to wait. */
    public long secondsToWait(final String key) {
        long now = System.nanoTime();
        // At most one sweep per window, so many clients at once cannot make every call scan the whole map.
        long swept = lastSweep.get();
        if (windows.size() > SWEEP_ABOVE && now - swept >= length && lastSweep.compareAndSet(swept, now)) {
            windows.values().removeIf(window -> now - window.start() >= length);
        }

        Window window = windows.compute(key, (k, old) -> old == null || now - old.start() >= length
                ? new Window(now, 1)
                : new Window(old.start(), Math.min(old.calls(), limit) + 1));

        if (window.calls() <= limit) {
            return 0;
        }
        long remaining = length - (now - window.start());
        return Math.max(1, (remaining + 999_999_999L) / 1_000_000_000L);
    }
}
