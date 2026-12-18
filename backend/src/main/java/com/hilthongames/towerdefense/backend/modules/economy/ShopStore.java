package com.hilthongames.towerdefense.backend.modules.economy;

import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.db.Tx;
import com.hilthongames.towerdefense.rules.TowerType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Every query on the shop and unlocks tables. Rows for towers that are no
 * longer in the game stay in the database, but are left out.
 */
final class ShopStore {
    private final Db db;

    ShopStore(Db db) {
        this.db = db;
    }

    static Optional<TowerType> towerNamed(String name) {
        return Arrays.stream(TowerType.values()).filter(tower -> tower.name().equals(name)).findFirst();
    }

    List<Offer> activeOffers() {
        return db.tx(tx -> tx.list("SELECT * FROM economy.shop WHERE active ORDER BY tower", ShopStore::read))
                .stream().flatMap(Optional::stream).toList();
    }

    Optional<Offer> activeOffer(Tx tx, TowerType tower) throws SQLException {
        return tx.one("SELECT * FROM economy.shop WHERE tower = ? AND active", ShopStore::read, tower.name())
                .flatMap(offer -> offer);
    }

    /** Adds the offer, or replaces the one for the same tower. */
    Offer save(Offer offer) {
        db.tx(tx -> tx.update("INSERT INTO economy.shop (tower, currency, price, active) VALUES (?, ?, ?, ?)"
                + " ON CONFLICT (tower) DO UPDATE SET currency = excluded.currency, price = excluded.price,"
                + " active = excluded.active",
                offer.tower().name(), offer.currency(), offer.price(), offer.active()));
        return offer;
    }

    List<TowerType> unlocked(UUID playerId) {
        return db.tx(tx -> tx.list("SELECT tower FROM economy.unlocks WHERE player_id = ?",
                rs -> towerNamed(rs.getString("tower")), playerId)).stream().flatMap(Optional::stream).toList();
    }

    /**
     * False when the player already has the tower. A second request at the same
     * moment waits here until the first has finished.
     */
    boolean addUnlock(Tx tx, UUID playerId, TowerType tower) throws SQLException {
        return tx.update("INSERT INTO economy.unlocks (player_id, tower) VALUES (?, ?) ON CONFLICT DO NOTHING",
                playerId, tower.name()) == 1;
    }

    private static Optional<Offer> read(ResultSet rs) throws SQLException {
        String currency = rs.getString("currency");
        long price = rs.getLong("price");
        boolean active = rs.getBoolean("active");
        return towerNamed(rs.getString("tower")).map(tower -> new Offer(tower, currency, price, active));
    }
}
