package com.hilthongames.towerdefense.backend.modules.runs;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Ids;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.events.EventBus;
import com.hilthongames.towerdefense.backend.modules.economy.contracts.TowersApi;
import com.hilthongames.towerdefense.rules.Action;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.TowerType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Starting, finishing and closing games; the rules of a single run are in
 * {@link Run}. Callers validate the input first.
 */
final class Runs {
    static final Duration ABANDON_AFTER = Duration.ofHours(6);

    private final Db db;
    private final EventBus bus;
    private final Clock clock;
    private final TowersApi towers;
    private final RunStore store;

    Runs(Db db, EventBus bus, Clock clock, TowersApi towers, RunStore store) {
        this.db = db;
        this.bus = bus;
        this.clock = clock;
        this.towers = towers;
        this.store = store;
    }

    Result<Run> get(UUID playerId, UUID id) {
        return Result.of(store.byId(playerId, id), Runs::notFound);
    }

    /**
     * Starts a game with the towers the player has now. A game that was still open
     * is closed without a reward.
     */
    Result<Run> start(UUID playerId, GameMap map, int rulesVersion) {
        if (rulesVersion != Game.RULES_VERSION) {
            return Result.fail(Run.otherRules());
        }
        Set<TowerType> available = towers.towersOf(playerId);
        return Result.ok(db.tx(tx -> {
            store.lockPlayer(tx, playerId);
            Instant now = clock.instant();
            store.abandonOpen(tx, playerId, now);
            return store.insert(tx, Ids.next(), playerId, map, available, now);
        }));
    }

    /**
     * Repeating this is safe: a finished run keeps its first result and pays only
     * once. The game is played again outside a transaction, because that takes a
     * while.
     */
    Result<Run> finish(UUID playerId, UUID id, List<Action> actions, int ticks) {
        return get(playerId, id).flatMap(run -> run.status() == Run.Status.FINISHED ? Result.ok(run)
                : run.check(actions, ticks, clock.instant())
                        .flatMap(game -> store(playerId, id, game, actions)));
    }

    /** Reads the run again under a lock: it may have been finished or closed meanwhile. */
    private Result<Run> store(UUID playerId, UUID id, Game game, List<Action> actions) {
        return db.tx(tx -> Result.of(store.lock(tx, playerId, id), Runs::notFound)
                .flatMap(run -> run.finish(game, clock.instant()).map(changed -> {
                    if (changed) {
                        store.saveResult(tx, run, game.currentTick(), actions);
                        bus.publishFrom(tx, RunsModule.SCHEMA, run);
                    }
                    return run;
                })));
    }

    int abandonStale() {
        Instant now = clock.instant();
        return store.abandonStartedBefore(now.minus(ABANDON_AFTER), now);
    }

    private static ApiError notFound() {
        return ApiError.notFound("The game");
    }
}
