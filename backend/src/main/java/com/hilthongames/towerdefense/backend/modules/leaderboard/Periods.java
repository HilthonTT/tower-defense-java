package com.hilthongames.towerdefense.backend.modules.leaderboard;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Result;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.IsoFields;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** The periods that have their own board: all time, and every ISO week in UTC. */
final class Periods {
    static final String ALL_TIME = "all-time";
    private static final String THIS_WEEK = "weekly";
    private static final Pattern WEEK = Pattern.compile("\\d{4}-W(0[1-9]|[1-4]\\d|5[0-3])");

    private Periods() {
    }

    /** The boards a game that ended at this moment counts for. */
    static List<String> at(Instant instant) {
        return List.of(ALL_TIME, week(instant));
    }

    /** @param period what the caller asked for; null means all time */
    static Result<String> parse(String period, Instant now) {
        if (period == null || period.equals(ALL_TIME)) {
            return Result.ok(ALL_TIME);
        }
        if (period.equals(THIS_WEEK)) {
            return Result.ok(week(now));
        }
        return WEEK.matcher(period).matches() ? Result.ok(period)
                : Result.fail(ApiError.invalid("period must be all-time, weekly or a week such as 2026-W51."));
    }

    static String week(Instant instant) {
        OffsetDateTime date = instant.atOffset(ZoneOffset.UTC);
        // Stored as a key, so it must not depend on the digits of the server's language.
        return String.format(Locale.ROOT, "%d-W%02d", date.get(IsoFields.WEEK_BASED_YEAR),
                date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
    }
}
