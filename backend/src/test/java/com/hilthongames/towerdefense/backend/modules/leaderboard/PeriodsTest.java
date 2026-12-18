package com.hilthongames.towerdefense.backend.modules.leaderboard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.hilthongames.towerdefense.backend.common.Result;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class PeriodsTest {
    private static final Instant NOW = Instant.parse("2026-12-18T12:00:00Z");

    @Test
    void weeksFollowTheIsoYear() {
        assertEquals("2026-W51", Periods.week(NOW));
        assertEquals("2026-W01", Periods.week(Instant.parse("2025-12-29T00:00:00Z")));
        assertEquals("2026-W53", Periods.week(Instant.parse("2027-01-03T23:59:59Z")));
    }

    @Test
    void weeksDoNotDependOnTheServersLanguage() {
        Locale before = Locale.getDefault();
        try {
            // Formats numbers with Arabic digits.
            Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"));
            assertEquals("2026-W51", Periods.week(NOW));
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    void readsThePeriodOfARequest() {
        assertEquals("all-time", Periods.parse(null, NOW).orThrow());
        assertEquals("all-time", Periods.parse("all-time", NOW).orThrow());
        assertEquals("2026-W51", Periods.parse("weekly", NOW).orThrow());
        assertEquals("2025-W07", Periods.parse("2025-W07", NOW).orThrow());
        for (String wrong : List.of("", "2026-W00", "2026-W54", "2026-W7", "monthly")) {
            assertInstanceOf(Result.Failure.class, Periods.parse(wrong, NOW), wrong);
        }
    }
}
