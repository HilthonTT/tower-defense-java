package com.hilthongames.towerdefense.backend.common.events;

import java.time.Instant;
import java.util.UUID;

/** An event as a subscriber receives it. */
public record Delivered<E extends Event>(UUID id, Instant occurredAt, E event) {

}
