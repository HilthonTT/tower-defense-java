package com.hilthongames.towerdefense.backend.modules.players.contracts;

import java.util.UUID;

import com.hilthongames.towerdefense.backend.common.Result;

/** What other modules may ask the players module directly. */
public interface PlayersApi {
    /** The same id, or not found when there is no such player. */
    Result<UUID> findPlayer(UUID playerId);
}
