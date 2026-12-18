package com.hilthongames.towerdefense.backend.modules.runs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.modules.runs.contracts.RunFinished;
import com.hilthongames.towerdefense.rules.Action;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.TowerType;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RunTest {
    private static final Instant START = Instant.parse("2026-01-31T12:00:00Z");
    private static final Instant LATER = START.plusSeconds(3600);
    private static final List<Action> IMPOSSIBLE = List.of(Action.sell(0, 0, 0));

    private static Run run(Run.Status status, int rulesVersion) {
        return new Run(UUID.randomUUID(), UUID.randomUUID(), GameMap.BORDERLAND, rulesVersion,
                EnumSet.of(TowerType.GUNNER), status, START, null, Run.Outcome.NONE);
    }

    private static String code(Result<?> result) {
        return assertInstanceOf(Result.Failure.class, result).error().code();
    }

    @Test
    void closedRunIsRefusedBeforeTheReplay() {
        assertEquals("run_closed", code(run(Run.Status.ABANDONED, Game.RULES_VERSION).check(IMPOSSIBLE, 0, LATER)));
    }

    @Test
    void runStartedUnderOtherRulesIsNotReplayed() {
        assertEquals("update_required",
                code(run(Run.Status.PLAYING, Game.RULES_VERSION - 1).check(List.of(), 0, LATER)));
    }

    @Test
    void badRecordingsAreRefused() {
        Run run = run(Run.Status.PLAYING, Game.RULES_VERSION);
        assertEquals("impossible_game", code(run.check(IMPOSSIBLE, 0, LATER)));
        assertEquals("too_fast", code(run.check(List.of(), Game.MAX_TICKS, START)));
    }

    @Test
    void finishesOnceAndKeepsWhatTheDatabaseCanStore() {
        Run run = run(Run.Status.PLAYING, Game.RULES_VERSION);
        Game game = run.check(List.of(), 60, LATER).orThrow();
        assertTrue(run.finish(game, LATER.plusNanos(123_456_789)).orThrow());
        Instant ended = LATER.plusNanos(123_456_000);
        assertEquals(ended, run.endedAt());
        assertEquals(ended, assertInstanceOf(RunFinished.class, run.takeEvents().getFirst()).endedAt());

        assertEquals(false, run.finish(game, LATER.plusSeconds(9)).orThrow());
        assertEquals(ended, run.endedAt());
        assertEquals(List.of(), run.takeEvents());
    }
}
