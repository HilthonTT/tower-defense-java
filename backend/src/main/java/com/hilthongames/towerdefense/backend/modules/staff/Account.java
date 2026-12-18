package com.hilthongames.towerdefense.backend.modules.staff;

import java.time.Instant;
import java.util.UUID;

/** A staff member as the API shows it. */
public record Account(UUID id, String email, String name, Role role, boolean active, Instant createdAt) {
}
