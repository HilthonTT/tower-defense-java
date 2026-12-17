package com.hilthongames.towerdefense.backend.modules.players;

import com.hilthongames.towerdefense.backend.common.db.Tx;
import com.hilthongames.towerdefense.backend.common.events.Delivered;
import com.hilthongames.towerdefense.backend.common.events.EventBus;
import com.hilthongames.towerdefense.backend.modules.players.contracts.PlayerLeveledUp;
import com.hilthongames.towerdefense.backend.modules.runs.contracts.RunFinished;
import java.sql.SQLException;

/** Gives a player the XP of a finished run and announces new levels. */
final class XpAwards implements EventBus.Handler<RunFinished> {
    private final EventBus bus;
    private final PlayerStore store;

    XpAwards(EventBus bus, PlayerStore store) {
        this.bus = bus;
        this.store = store;
    }

    @Override
    public void handle(Tx tx, Delivered<RunFinished> delivered) throws SQLException {
        RunFinished run = delivered.event();
        if (run.xp() <= 0) {
            return;
        }
        // Throwing makes the event bus try again later, and park the event if the player never shows up.
        Player before = store.lock(tx, run.playerId())
                .orElseThrow(() -> new IllegalStateException("No player " + run.playerId())).player();
        long xp = before.xp() + run.xp();
        int level = Levels.levelFor(xp);
        store.setXp(tx, before.id(), xp, level);
        if (level > before.level()) {
            bus.publish(tx, PlayersModule.SCHEMA, new PlayerLeveledUp(before.id(), before.level(), level));
        }
    }
}
