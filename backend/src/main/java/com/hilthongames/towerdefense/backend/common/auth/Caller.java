package com.hilthongames.towerdefense.backend.common.auth;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Who is calling an admin endpoint.
 *
 * @param staffId null for the admin key
 * @param name    an email address, or "admin key"
 */
public record Caller(UUID staffId, String name, Set<Permission> permissions) {
    public Caller {
        permissions = Set.copyOf(permissions);
    }

    public static Caller adminKey() {
        return new Caller(null, "admin key", EnumSet.allOf(Permission.class));
    }
}
