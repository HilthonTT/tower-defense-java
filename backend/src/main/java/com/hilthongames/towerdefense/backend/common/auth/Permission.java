package com.hilthongames.towerdefense.backend.common.auth;

/**
 * What someone may do on the admin endpoints. Roles in the staff module combine
 * these.
 */
public enum Permission {
    /** See games, keys (never the key itself) and players. */
    GAMES_READ,
    /** Create games, create and revoke keys. */
    GAMES_MANAGE,
    /** Give players coins and gems. */
    PLAYERS_MANAGE,
    SHOP_MANAGE,
    /** See subscriptions, counters and failed events. */
    SYSTEM_READ,
    /** Retry failed events. */
    SYSTEM_MANAGE,
    STAFF_MANAGE
}
