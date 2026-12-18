package com.hilthongames.towerdefense.backend.modules.leaderboard;

import com.hilthongames.towerdefense.backend.common.db.Tx;
import com.hilthongames.towerdefense.backend.common.events.Delivered;
import com.hilthongames.towerdefense.backend.modules.players.contracts.PlayerRegistered;
import com.hilthongames.towerdefense.backend.modules.runs.contracts.RunFinished;
import java.sql.SQLException;

/** Keeps the boards up to date with what happens in other modules. */
final class LeaderboardUpdates {
    private final LeaderboardStore store;

    LeaderboardUpdates(LeaderboardStore store) {
        this.store = store;
    }

    void recordRun(Tx tx, Delivered<RunFinished> delivered) throws SQLException {
        RunFinished run = delivered.event();
        if (run.score() == 0) {
            return; // Given up before anything happened.
        }
        for (String period : Periods.at(run.endedAt())) {
            store.record(tx, period, run);
        }
    }

    void saveName(Tx tx, Delivered<PlayerRegistered> delivered) throws SQLException {
        store.saveName(tx, delivered.event().playerId(), delivered.event().username());
    }
}
