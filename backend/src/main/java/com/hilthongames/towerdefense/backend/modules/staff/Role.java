package com.hilthongames.towerdefense.backend.modules.staff;

import java.util.EnumSet;
import java.util.Set;

import com.hilthongames.towerdefense.backend.common.auth.Permission;

/**
 * What each role may do. A change here applies to everyone with the role after
 * a restart.
 */
public enum Role {
    /** Everything, including other people's accounts. */
    OWNER(EnumSet.allOf(Permission.class)),
    /** Runs the game, but cannot manage staff. */
    MANAGER(EnumSet.complementOf(EnumSet.of(Permission.STAFF_MANAGE))),
    /** Looks things up, changes nothing. */
    SUPPORT(EnumSet.of(Permission.GAMES_READ, Permission.SYSTEM_READ));

    private final Set<Permission> permissions;

    Role(Set<Permission> permissions) {
        this.permissions = Set.copyOf(permissions);
    }

    public Set<Permission> permissions() {
        return permissions;
    }
}
