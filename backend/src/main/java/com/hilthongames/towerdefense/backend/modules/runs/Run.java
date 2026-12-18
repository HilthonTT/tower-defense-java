package com.hilthongames.towerdefense.backend.modules.runs;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Entity;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.modules.runs.contracts.RunFinished;
import com.hilthongames.towerdefense.rules.Action;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.Replay;
import com.hilthongames.towerdefense.rules.TowerType;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * One game a player started: PLAYING, then FINISHED with a checked result, or
 * ABANDONED without one.
 */
final class Run extends Entity {
    /**
     * The fastest the game can be played, with some room for a clock that is
     * slightly off.
     */
    private static final int MAX_SPEED = 3;
    private static final Duration CLOCK_TOLERANCE = Duration.ofSeconds(3);

    enum Status {
        PLAYING, FINISHED, ABANDONED
    }

    record Outcome(boolean won, long score, int stars, int wavesCleared, int coins, int xp) {
        static final Outcome NONE = new Outcome(false, 0, 0, 0, 0, 0);
    }

    record View(UUID id, String map, Set<TowerType> towers, Status status, Instant startedAt, Instant endedAt,
            boolean won, long score, int stars, int wavesCleared, int coins, int xp) {
    }

    final UUID id;
    final UUID playerId;
    final GameMap map;
    /** The rules the game started with; other rules would give another result. */
    final int rulesVersion;
    final Set<TowerType> towers;
    final Instant startedAt;
    private Status status;
    private Instant endedAt;
    private Outcome outcome;

    Run(UUID id, UUID playerId, GameMap map, int rulesVersion, Set<TowerType> towers, Status status,
            Instant startedAt, Instant endedAt, Outcome outcome) {
        this.id = id;
        this.playerId = playerId;
        this.map = map;
        this.rulesVersion = rulesVersion;
        this.towers = towers;
        this.status = status;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.outcome = outcome;
    }

    /**
     * Plays the recording again to find the result. The player's own computer is
     * never asked for a score, because a changed game could send any number.
     */
    Result<Game> check(List<Action> actions, int ticks, Instant now) {
        // Checked first: playing a whole game again is slow.
        if (status == Status.ABANDONED) {
            return Result.fail(closed());
        }
        if (rulesVersion != Game.RULES_VERSION) {
            return Result.fail(otherRules());
        }
        Duration played = Duration.ofMillis(ticks * 1000L / Game.TICKS_PER_SECOND / MAX_SPEED);
        if (Duration.between(startedAt, now).plus(CLOCK_TOLERANCE).compareTo(played) < 0) {
            return Result.fail(ApiError.conflict("too_fast", "This game took less time than it needs."));
        }
        return Result.of(Replay.play(map, towers, actions, ticks),
                () -> ApiError.of(422, "impossible_game", "These moves are not possible in this game."));
    }

    /** False when the run was already finished; it then keeps its first result. */
    Result<Boolean> finish(Game game, Instant now) {
        if (status == Status.FINISHED) {
            return Result.ok(false);
        }

        if (status == Status.ABANDONED) {
            return Result.fail(closed());
        }

        RewardPolicy.Reward reward = RewardPolicy.rewardFor(game);
        status = Status.FINISHED;
        // The database keeps microseconds; repeating the request must give the same time.
        endedAt = now.truncatedTo(ChronoUnit.MICROS);
        outcome = new Outcome(game.state() == Game.State.WON, game.score(), game.stars(), game.wavesCleared(),
                reward.coins(), reward.xp());

        raise(new RunFinished(id, playerId, map.id(), endedAt, outcome.won(), outcome.score(), outcome.coins(),
                outcome.xp()));

        return Result.ok(true);
    }

    static ApiError otherRules() {
        return ApiError.conflict("update_required",
                "This game uses other rules than the server. Install the newest version.");
    }

    private static ApiError closed() {
        return ApiError.conflict("run_closed", "This game was already closed.");
    }

    Status status() {
        return status;
    }

    Instant endedAt() {
        return endedAt;
    }

    Outcome outcome() {
        return outcome;
    }

    View view() {
        return new View(id, map.id(), towers, status, startedAt, endedAt, outcome.won(), outcome.score(),
                outcome.stars(), outcome.wavesCleared(), outcome.coins(), outcome.xp());
    }
}
