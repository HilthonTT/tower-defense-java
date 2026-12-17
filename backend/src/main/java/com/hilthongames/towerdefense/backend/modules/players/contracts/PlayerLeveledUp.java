package com.hilthongames.towerdefense.backend.modules.players.contracts;

import java.util.UUID;

import com.hilthongames.towerdefense.backend.common.events.Event;

public record PlayerLeveledUp(UUID playerId, int fromLevel, int toLevel) implements Event {
}
