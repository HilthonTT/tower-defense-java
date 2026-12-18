package com.hilthongames.towerdefense.backend.modules.economy;

import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.db.Tx;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** Reads balances and the ledger; only {@link Wallets} changes them. */
final class WalletStore {
    private final Db db;

    WalletStore(Db db) {
        this.db = db;
    }

    /** Every currency, also those the player never had. */
    Map<String, Long> balances(UUID playerId) {
        Map<String, Long> balances = new TreeMap<>();
        Currencies.ALL.forEach(currency -> balances.put(currency, 0L));
        db.tx(tx -> tx.list("SELECT currency, balance FROM economy.wallets WHERE player_id = ?",
                rs -> balances.put(rs.getString("currency"), rs.getLong("balance")), playerId));
        return balances;
    }

    /** The latest changes, newest first. */
    List<LedgerEntry> ledger(UUID playerId, int limit) {
        return db.tx(tx -> tx.list("SELECT * FROM economy.ledger WHERE player_id = ? ORDER BY id DESC LIMIT ?",
                rs -> new LedgerEntry(rs.getLong("id"), rs.getString("currency"), rs.getLong("delta"),
                        rs.getLong("balance_after"), rs.getString("reason"), rs.getString("reference"),
                        Tx.instant(rs, "created_at")),
                playerId, limit));
    }
}
