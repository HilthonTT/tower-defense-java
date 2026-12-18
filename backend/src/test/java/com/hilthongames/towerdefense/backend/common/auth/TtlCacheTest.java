package com.hilthongames.towerdefense.backend.common.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TtlCacheTest {
    private final TtlCache<String, Integer> cache = new TtlCache<>(Duration.ofMinutes(1));

    @Test
    void loadsAValueOnce() {
        assertEquals(Optional.of(1), cache.get("a", key -> Optional.of(1)));
        assertEquals(Optional.of(1), cache.get("a", key -> Optional.of(2)));
        assertEquals(Optional.empty(), cache.get("b", key -> Optional.empty()));
        assertEquals(Optional.of(3), cache.get("b", key -> Optional.of(3)));
    }

    @Test
    void doesNotKeepAValueThatWasRemovedWhileLoading() {
        // Used to keep a blocked player signed in: read as active, blocked and forgotten, then remembered.
        cache.get("a", key -> {
            cache.remove(key);
            return Optional.of(1);
        });
        assertEquals(Optional.empty(), cache.get("a"));
    }
}
