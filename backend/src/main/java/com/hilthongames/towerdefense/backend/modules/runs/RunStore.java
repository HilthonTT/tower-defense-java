package com.hilthongames.towerdefense.backend.modules.runs;

import com.hilthongames.towerdefense.backend.common.Json;
import com.hilthongames.towerdefense.backend.common.Page;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.db.Tx;
import com.hilthongames.towerdefense.rules.Action;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.TowerType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Every query on the runs table. */
final class RunStore {
    /**
     * Results on maps that are no longer in the game stay in the database, but are
     * not shown.
     */
    static final List<String> MAPS = Arrays.stream(GameMap.values()).map(GameMap::id).toList();

    private final Db db;

    RunStore(Db db) {
        this.db = db;
    }

    /** Only the player's own runs are found. */
    Optional<Run> byId(UUID playerId, UUID id) {
        return db.tx(tx -> tx.one("SELECT * FROM runs.runs WHERE id = ? AND player_id = ? AND map = ANY(?)",
                RunStore::read, id, playerId, maps()));
    }

    /** Locks the row until the transaction ends. */
    Optional<Run> lock(Tx tx, UUID playerId, UUID id) throws SQLException {
        return tx.one("SELECT * FROM runs.runs WHERE id = ? AND player_id = ? AND map = ANY(?) FOR UPDATE",
                RunStore::read, id, playerId, maps());
    }

    /** Two starts at once take turns, so the second closes the first. */
    void lockPlayer(Tx tx, UUID playerId) throws SQLException {
        tx.list("SELECT pg_advisory_xact_lock(hashtextextended('runs:' || ?, 0))", rs -> true, playerId.toString());
    }

    void abandonOpen(Tx tx, UUID playerId, Instant now) throws SQLException {
        tx.update("UPDATE runs.runs SET status = 'ABANDONED', ended_at = ? WHERE player_id = ? AND status = 'PLAYING'",
                now, playerId);
    }

    int abandonStartedBefore(Instant limit, Instant now) {
        return db.tx(tx -> tx.update("UPDATE runs.runs SET status = 'ABANDONED', ended_at = ?"
                + " WHERE status = 'PLAYING' AND started_at < ?", now, limit));
    }

    Run insert(Tx tx, UUID id, UUID playerId, GameMap map, Set<TowerType> towers, Instant now) throws SQLException {
        return tx.one("INSERT INTO runs.runs (id, player_id, map, rules_version, towers, status, started_at)"
                + " VALUES (?, ?, ?, ?, ?, 'PLAYING', ?) RETURNING *",
                RunStore::read, id, playerId, map.id(), Game.RULES_VERSION,
                towers.stream().map(TowerType::name).toArray(String[]::new), now).orElseThrow();
    }

    void saveResult(Tx tx, Run run, int ticks, List<Action> actions) throws SQLException {
        Run.Outcome outcome = run.outcome();
        tx.update("UPDATE runs.runs SET status = ?, ended_at = ?, won = ?, score = ?, stars = ?, waves_cleared = ?,"
                + " coins = ?, xp = ?, ticks = ?, actions = ?::jsonb WHERE id = ?",
                run.status().name(), run.endedAt(), outcome.won(), outcome.score(), outcome.stars(),
                outcome.wavesCleared(), outcome.coins(), outcome.xp(), ticks, Json.write(actions), run.id);
    }

    /** Finished games, newest first. */
    Page<Run.View> history(UUID playerId, Page.Paging paging) {
        return db.tx(tx -> {
            long total = tx.one("SELECT count(*) FROM runs.runs WHERE player_id = ? AND status = 'FINISHED'"
                    + " AND map = ANY(?)", rs -> rs.getLong(1), playerId, maps()).orElseThrow();
            return paging.of(tx.list("SELECT * FROM runs.runs WHERE player_id = ? AND status = 'FINISHED'"
                    + " AND map = ANY(?) ORDER BY started_at DESC, id LIMIT ? OFFSET ?", rs -> read(rs).view(),
                    playerId, maps(), paging.pageSize(), paging.offset()), total);
        });
    }

    /** The player's best result on each map played so far. */
    List<BestResult> best(UUID playerId) {
        return db.tx(tx -> tx.list("SELECT map, max(score) AS score, max(stars) AS stars,"
                + " count(*) FILTER (WHERE won) AS wins, count(*) AS games FROM runs.runs"
                + " WHERE player_id = ? AND status = 'FINISHED' AND map = ANY(?) GROUP BY map ORDER BY map",
                rs -> new BestResult(rs.getString("map"), rs.getLong("score"), rs.getInt("stars"), rs.getInt("wins"),
                        rs.getInt("games")),
                playerId, maps()));
    }

    private static String[] maps() {
        return MAPS.toArray(String[]::new);
    }

    private static Run read(ResultSet rs) throws SQLException {
        Run.Status status = Run.Status.valueOf(rs.getString("status"));
        // The result columns are null until the run is finished.
        Run.Outcome outcome = status != Run.Status.FINISHED ? Run.Outcome.NONE
                : new Run.Outcome(rs.getBoolean("won"), rs.getLong("score"), rs.getInt("stars"),
                        rs.getInt("waves_cleared"), rs.getInt("coins"), rs.getInt("xp"));
        return new Run(Tx.uuid(rs, "id"), Tx.uuid(rs, "player_id"), GameMap.byId(rs.getString("map")).orElseThrow(),
                rs.getInt("rules_version"), towers((String[]) rs.getArray("towers").getArray()), status,
                Tx.instant(rs, "started_at"), Tx.instant(rs, "ended_at"), outcome);
    }

    /** Leaves out towers that are no longer in the game, so old results can still be shown. */
    private static Set<TowerType> towers(String[] names) {
        Set<String> stored = Set.of(names);
        Set<TowerType> towers = EnumSet.allOf(TowerType.class);
        towers.removeIf(tower -> !stored.contains(tower.name()));
        return towers;
    }
}
