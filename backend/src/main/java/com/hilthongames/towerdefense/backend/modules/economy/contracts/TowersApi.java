package com.hilthongames.towerdefense.backend.modules.economy.contracts;

import com.hilthongames.towerdefense.rules.TowerType;
import java.util.Set;
import java.util.UUID;

/** What other modules may ask the economy module directly. */
public interface TowersApi {
    /** The towers everyone has and those the player unlocked. */
    Set<TowerType> towersOf(UUID playerId);
}
