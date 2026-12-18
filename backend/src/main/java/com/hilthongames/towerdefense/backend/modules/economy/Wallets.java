package com.hilthongames.towerdefense.backend.modules.economy;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Money;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.db.Tx;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

/**
 * The only code that changes a balance. Every change also writes a ledger row
 * in the same transaction.
 */
final class Wallets {
    record Change(long delta, long balance, boolean repeated) {
    }

    private Wallets() {
    }

    /**
     * Adds the amount, or takes it when negative. Safe to repeat: a reference
     * changes a player's wallets only once, whatever the currency.
     */
    static Result<Change> change(Tx tx, UUID playerId, Money change, String reason, String reference)
            throws SQLException {
        String currency = change.currency();
        long delta = change.amount();

        // All changes to one player's wallets take turns, so the checks below cannot
        // race. A lock on one wallet is not enough: a reference covers all of them.
        tx.list("SELECT pg_advisory_xact_lock(hashtextextended('wallets:' || ?, 0))", rs -> true,
                playerId.toString());
        tx.update("INSERT INTO economy.wallets (player_id, currency) VALUES (?, ?) ON CONFLICT DO NOTHING",
                playerId, currency);
        long balance = tx.one("SELECT balance FROM economy.wallets WHERE player_id = ? AND currency = ?",
                rs -> rs.getLong(1), playerId, currency).orElseThrow();
        Optional<Money> previous = tx.one("SELECT currency, delta FROM economy.ledger"
                + " WHERE player_id = ? AND reference = ?",
                rs -> new Money(rs.getString("currency"), rs.getLong("delta")), playerId, reference);
        if (previous.isPresent()) {
            if (!previous.get().equals(change)) {
                return Result.fail(ApiError.conflict("reference_reused",
                        "This reference was already used for a different amount or currency."));
            }
            return Result.ok(new Change(delta, balance, true));
        }
        long after = balance + delta;
        if (after < 0) {
            return Result.fail(ApiError.conflict("insufficient_funds",
                    "The player does not have enough " + currency + "."));
        }
        if (after > Money.MAX) {
            return Result.fail(ApiError.conflict("balance_limit", "The wallet cannot hold that much."));
        }
        tx.update("UPDATE economy.wallets SET balance = ? WHERE player_id = ? AND currency = ?",
                after, playerId, currency);
        tx.update("INSERT INTO economy.ledger (player_id, currency, delta, balance_after, reason, reference)"
                + " VALUES (?, ?, ?, ?, ?, ?)", playerId, currency, delta, after, reason, reference);
        return Result.ok(new Change(delta, after, false));
    }
}
