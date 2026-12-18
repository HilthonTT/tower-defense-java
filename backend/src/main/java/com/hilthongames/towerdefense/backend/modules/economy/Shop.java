package com.hilthongames.towerdefense.backend.modules.economy;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Money;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.db.Tx;
import com.hilthongames.towerdefense.rules.TowerType;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/** Which towers a player has, and buying new ones. */
final class Shop {
    private final Db db;
    private final ShopStore store;

    Shop(Db db, ShopStore store) {
        this.db = db;
        this.store = store;
    }

    /** The towers everyone has and those the player unlocked. */
    Set<TowerType> towersOf(UUID playerId) {
        Set<TowerType> towers = EnumSet.noneOf(TowerType.class);
        Arrays.stream(TowerType.values()).filter(TowerType::starter).forEach(towers::add);
        towers.addAll(store.unlocked(playerId));
        return towers;
    }

    /**
     * Takes the price and unlocks the tower, or does neither. Asking again for a
     * tower you have costs nothing. Returns all the player's towers.
     */
    Result<Set<TowerType>> unlock(UUID playerId, TowerType tower) {
        Result<TowerType> unlocked = tower.starter() ? Result.ok(tower) : db.tx(tx -> buy(tx, playerId, tower));
        return unlocked.map(done -> towersOf(playerId));
    }

    /** A failure rolls the transaction back, and the new unlock with it. */
    private Result<TowerType> buy(Tx tx, UUID playerId, TowerType tower) throws SQLException {
        if (!store.addUnlock(tx, playerId, tower)) {
            return Result.ok(tower);
        }
        return Result.of(store.activeOffer(tx, tower), () -> ApiError.notFound("This tower in the shop"))
                .flatMap(offer -> offer.price() == 0 ? Result.ok(tower)
                        : Wallets.change(tx, playerId, new Money(offer.currency(), offer.price()).negated(), "tower",
                                "tower:" + tower.name()).map(change -> tower));
    }
}
