package com.hilthongames.towerdefense.backend.modules.economy;

import com.hilthongames.towerdefense.backend.common.Money;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.db.Tx;
import com.hilthongames.towerdefense.backend.common.events.Delivered;
import com.hilthongames.towerdefense.backend.modules.players.contracts.PlayerLeveledUp;
import com.hilthongames.towerdefense.backend.modules.players.contracts.PlayersApi;
import com.hilthongames.towerdefense.backend.modules.runs.contracts.RunFinished;
import java.sql.SQLException;
import java.util.UUID;

/** Everything that pays a player: finished runs, new levels and grants by staff. */
final class Rewards {
    private static final int GEMS_PER_LEVEL = 5;

    private final Db db;
    private final PlayersApi players;

    Rewards(Db db, PlayersApi players) {
        this.db = db;
        this.players = players;
    }

    void forRun(Tx tx, Delivered<RunFinished> delivered) throws SQLException {
        RunFinished run = delivered.event();
        if (run.coins() > 0) {
            Wallets.change(tx, run.playerId(), new Money(Currencies.COINS, run.coins()), "game_reward",
                    "run:" + run.runId()).orThrow();
        }
    }

    void forLevel(Tx tx, Delivered<PlayerLeveledUp> delivered) throws SQLException {
        PlayerLeveledUp up = delivered.event();
        Money gems = new Money(Currencies.GEMS, GEMS_PER_LEVEL).times(up.toLevel() - up.fromLevel()).orThrow();
        Wallets.change(tx, up.playerId(), gems, "level_up", "level:" + up.toLevel()).orThrow();
    }

    /**
     * For staff, to make up for a problem. Safe to repeat: the same reference pays
     * a player only once.
     */
    Result<GrantResult> grant(UUID playerId, Money money, String reason, String reference) {
        return players.findPlayer(playerId)
                .flatMap(id -> db.tx(tx -> Wallets.change(tx, id, money, reason, "grant:" + reference)))
                .map(change -> new GrantResult(money.currency(), money.amount(), change.balance(),
                        change.repeated()));
    }
}
