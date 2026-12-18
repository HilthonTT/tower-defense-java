package com.hilthongames.towerdefense.backend.modules.runs;

import com.hilthongames.towerdefense.rules.Game;

/**
 * What a player earns for one game. Giving up early still pays for the waves
 * that were cleared.
 */
final class RewardPolicy {
    record Reward(int coins, int xp) {
    }

    private RewardPolicy() {
    }

    static Reward rewardFor(Game game) {
        boolean won = game.state() == Game.State.WON;

        return new Reward(game.wavesCleared() * 5 + (won ? 50 : 0) + game.stars() * 25,
                game.wavesCleared() * 10 + (won ? 100 : 0));
    }
}
