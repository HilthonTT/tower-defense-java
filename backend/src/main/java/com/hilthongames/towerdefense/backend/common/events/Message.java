package com.hilthongames.towerdefense.backend.common.events;

import java.time.Instant;
import java.util.UUID;

/**
 * An event on its way from an outbox to its subscribers. The payload is JSON.
 */
public record Message(UUID id, String type, String payload, Instant occurredAt) {

}
