package com.hilthongames.towerdefense.backend.modules.players.contracts;

import java.util.UUID;

import com.hilthongames.towerdefense.backend.common.events.Event;

public record PlayerRegistered(UUID playerId, String username) implements Event {
}
