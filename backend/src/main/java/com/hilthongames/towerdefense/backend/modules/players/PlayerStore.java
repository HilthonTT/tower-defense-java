package com.hilthongames.towerdefense.backend.modules.players;

import com.hilthongames.towerdefense.backend.common.Page;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.db.Filters;
import com.hilthongames.towerdefense.backend.common.db.Tx;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Every query on the players table. */
final class PlayerStore {
    private final Db db;

    PlayerStore(Db db) {
        this.db = db;
    }

    Optional<PlayerAccount> byId(UUID id) {
        return db.tx(tx -> tx.one("SELECT * FROM players.players WHERE id = ?", PlayerStore::read, id));
    }

    /** Usernames are unique regardless of case. */
    Optional<PlayerAccount> byUsername(String username) {
        return db.tx(tx -> tx.one("SELECT * FROM players.players WHERE lower(username) = lower(?)",
                PlayerStore::read, username));
    }

    /** Empty when the username is taken. */
    Optional<PlayerAccount> insert(Tx tx, UUID id, String username, String passwordHash, Instant now)
            throws SQLException {
        return tx.one("INSERT INTO players.players (id, username, password_hash, created_at, last_login_at)"
                + " VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING RETURNING *",
                PlayerStore::read, id, username, passwordHash, now, now);
    }

    Optional<PlayerAccount> recordLogin(UUID id, Instant at) {
        return db.tx(tx -> tx.one("UPDATE players.players SET last_login_at = ? WHERE id = ? RETURNING *",
                PlayerStore::read, at, id));
    }

    /**
     * Sets a new password and signs the player out everywhere. Empty when the
     * account changed since it was read, for example by another password change.
     */
    Optional<PlayerAccount> changePassword(UUID id, int tokenVersion, String passwordHash) {
        return db.tx(tx -> tx.one("UPDATE players.players SET password_hash = ?, token_version = token_version + 1"
                + " WHERE id = ? AND token_version = ? RETURNING *",
                PlayerStore::read, passwordHash, id, tokenVersion));
    }

    Optional<PlayerAccount> setActive(UUID id, boolean active) {
        return db.tx(tx -> tx.one("UPDATE players.players SET active = ? WHERE id = ? RETURNING *",
                PlayerStore::read, active, id));
    }

    Page<Player> search(Optional<String> username, Page.Paging paging) {
        Filters filters = new Filters();
        username.ifPresent(text -> filters.and("username ILIKE ?", Filters.contains(text)));
        return db.tx(tx -> {
            long total = tx.one("SELECT count(*) FROM players.players" + filters.where(), rs -> rs.getLong(1),
                    filters.values()).orElseThrow();
            return paging.of(tx.list("SELECT * FROM players.players" + filters.where()
                    + " ORDER BY last_login_at DESC, id LIMIT ? OFFSET ?",
                    rs -> read(rs).player(), filters.values(paging.pageSize(), paging.offset())), total);
        });
    }

    /** Locks the row until the transaction ends. */
    Optional<PlayerAccount> lock(Tx tx, UUID id) throws SQLException {
        return tx.one("SELECT * FROM players.players WHERE id = ? FOR UPDATE", PlayerStore::read, id);
    }

    void setXp(Tx tx, UUID id, long xp, int level) throws SQLException {
        tx.update("UPDATE players.players SET xp = ?, level = ? WHERE id = ?", xp, level, id);
    }

    private static PlayerAccount read(ResultSet rs) throws SQLException {
        Player player = Player.of(Tx.uuid(rs, "id"), rs.getString("username"), rs.getBoolean("active"),
                rs.getLong("xp"), rs.getInt("level"), Tx.instant(rs, "created_at"), Tx.instant(rs, "last_login_at"));
        return new PlayerAccount(player, rs.getString("password_hash"), rs.getInt("token_version"));
    }
}
