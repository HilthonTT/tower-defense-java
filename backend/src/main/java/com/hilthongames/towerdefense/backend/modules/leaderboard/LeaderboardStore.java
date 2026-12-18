package com.hilthongames.towerdefense.backend.modules.leaderboard;

import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.db.Tx;
import com.hilthongames.towerdefense.backend.modules.runs.contracts.RunFinished;
import com.hilthongames.towerdefense.rules.GameMap;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Every query on the leaderboard tables. With equal scores, whoever reached the
 * score first ranks higher.
 */
final class LeaderboardStore {
    private final Db db;

    LeaderboardStore(Db db) {
        this.db = db;
    }

    List<Entry> top(GameMap map, String period, int limit) {
        return db.tx(tx -> tx.list("SELECT row_number() OVER (ORDER BY e.best_score DESC, e.achieved_at,"
                + " e.player_id) AS rank, e.*, n.username FROM leaderboards.entries e"
                + " LEFT JOIN leaderboards.player_names n USING (player_id)"
                + " WHERE e.map = ? AND e.period = ? ORDER BY rank LIMIT ?",
                LeaderboardStore::read, map.id(), period, limit));
    }

    /** The player's own place; the order must be the same as in {@link #top}. */
    Optional<Entry> find(GameMap map, String period, UUID playerId) {
        return db.tx(tx -> tx.one("SELECT (SELECT count(*) + 1 FROM leaderboards.entries b"
                + " WHERE b.map = e.map AND b.period = e.period"
                + " AND (b.best_score > e.best_score OR (b.best_score = e.best_score"
                + " AND (b.achieved_at, b.player_id) < (e.achieved_at, e.player_id)))) AS rank,"
                + " e.*, n.username FROM leaderboards.entries e"
                + " LEFT JOIN leaderboards.player_names n USING (player_id)"
                + " WHERE e.map = ? AND e.period = ? AND e.player_id = ?",
                LeaderboardStore::read, map.id(), period, playerId));
    }

    /**
     * Counts a run for one period. Correct in any order of arrival: the best score
     * wins, and on a tie the earliest time.
     */
    void record(Tx tx, String period, RunFinished run) throws SQLException {
        tx.update("INSERT INTO leaderboards.entries AS e"
                + " (map, period, player_id, best_score, wins, games, achieved_at)"
                + " VALUES (?, ?, ?, ?, ?, 1, ?)"
                + " ON CONFLICT (map, period, player_id) DO UPDATE SET"
                + " achieved_at = CASE WHEN excluded.best_score > e.best_score THEN excluded.achieved_at"
                + " WHEN excluded.best_score = e.best_score THEN least(e.achieved_at, excluded.achieved_at)"
                + " ELSE e.achieved_at END,"
                + " best_score = greatest(e.best_score, excluded.best_score),"
                + " wins = e.wins + excluded.wins, games = e.games + 1",
                run.map(), period, run.playerId(), run.score(), run.won() ? 1 : 0, run.endedAt());
    }

    void saveName(Tx tx, UUID playerId, String username) throws SQLException {
        tx.update("INSERT INTO leaderboards.player_names (player_id, username) VALUES (?, ?) ON CONFLICT DO NOTHING",
                playerId, username);
    }

    private static Entry read(ResultSet rs) throws SQLException {
        return new Entry(rs.getLong("rank"), Tx.uuid(rs, "player_id"), rs.getString("username"),
                rs.getLong("best_score"), rs.getInt("wins"), rs.getInt("games"));
    }
}
