package com.hilthongames.towerdefense.backend.modules.players;

import java.time.Instant;
import java.util.UUID;

/**
 * A player as the API shows it.
 *
 * @param levelXp     total XP needed for the current level
 * @param nextLevelXp total XP needed for the next level; null at the highest level
 */
public record Player(UUID id, String username, boolean active, long xp, int level, long levelXp, Long nextLevelXp,
        Instant createdAt, Instant lastLoginAt) {

    /** Fills in the level thresholds from the level. */
    static Player of(UUID id, String username, boolean active, long xp, int level, Instant createdAt,
            Instant lastLoginAt) {
        return new Player(id, username, active, xp, level, Levels.xpForLevel(level),
                level < Levels.MAX ? Levels.xpForLevel(level + 1) : null, createdAt, lastLoginAt);
    }
}
