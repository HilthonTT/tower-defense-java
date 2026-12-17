package com.hilthongames.towerdefense.backend.modules.runs.contracts;

import com.hilthongames.towerdefense.backend.common.events.Event;
import java.time.Instant;
import java.util.UUID;

/** A game was played to the end, or given up, and its result was checked. */
public record RunFinished(UUID runId, UUID playerId, String map, Instant endedAt, boolean won, long score, int coins,
        int xp) implements Event {
}
