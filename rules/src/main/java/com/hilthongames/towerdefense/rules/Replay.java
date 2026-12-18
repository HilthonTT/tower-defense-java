package com.hilthongames.towerdefense.rules;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Plays a recorded game again. */
public final class Replay {
    public static final int MAX_ACTIONS = 3000;

    private Replay() {
    }

    /**
     * Returns the game as it stands after {@code ticks}, or earlier when it was
     * decided. Empty when the recording is not possible: an action out of order, or one the rules refuse.
     */
    public static Optional<Game> play(GameMap map, Set<TowerType> unlocked, List<Action> actions, int ticks) {
        if (actions.size() > MAX_ACTIONS || ticks < 0 || ticks > Game.MAX_TICKS) {
            return Optional.empty();
        }

        Game game = new Game(map, unlocked);
        for (Action action : actions) {
            if (action == null || action.tick() < game.currentTick()
                    || action.tick() > ticks) {
                return Optional.empty();
            }

            advance(game, action.tick());
            if (game.perform(action) != Game.Answer.OK) {
                return Optional.empty();
            }
        }

        advance(game, ticks);
        return Optional.of(game);
    }

    private static void advance(Game game, int until) {
        while (game.currentTick() < until && game.state() == Game.State.PLAYING) {
            game.tick();
        }
    }
}
