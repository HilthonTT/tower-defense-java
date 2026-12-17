package com.hilthongames.towerdefense.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class GameTest {
    @Test
    void unlockedTowersKeepAFixedOrder() {
        // Set.copyOf used to give a different order on every run of the JVM.
        Set<TowerType> given = new HashSet<>(List.of(TowerType.ROCKET, TowerType.GUNNER, TowerType.TWIN));
        Game game = new Game(GameMap.BORDERLAND, given);
        assertEquals(List.of(TowerType.GUNNER, TowerType.TWIN, TowerType.ROCKET), List.copyOf(game.unlocked()));
        assertThrows(UnsupportedOperationException.class, () -> game.unlocked().add(TowerType.CANNON));
    }

    @Test
    void noTowersUnlockedIsAllowed() {
        Game game = new Game(GameMap.BORDERLAND, Set.of());
        assertEquals(Game.Answer.TOWER_LOCKED, game.perform(Action.build(0, 0, 0, TowerType.GUNNER)));
    }

    @Test
    void obstaclesComeInReadingOrder() {
        Game game = new Game(GameMap.BORDERLAND, Set.of());
        List<GameMap.Tile> expected = GameMap.BORDERLAND.things().entrySet().stream()
                .filter(entry -> entry.getValue().obstacle()).map(java.util.Map.Entry::getKey).toList();
        assertEquals(expected, List.copyOf(game.obstacles().keySet()));
    }

    @Test
    void actionWithoutTypeIsRefused() {
        // Used to throw from the middle of a replay, inside Game.perform.
        assertThrows(NullPointerException.class, () -> new Action(0, null, 0, 0, null));
    }

    @Test
    void wavesOutsideThePlanAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> Waves.groups(GameMap.FORK, 0));
        assertThrows(IllegalArgumentException.class, () -> Waves.groups(GameMap.FORK, Waves.COUNT + 1));
        assertEquals(1, Waves.groups(GameMap.FORK, 1).size());
    }

    @Test
    void sameActionsGiveTheSameGame() {
        for (GameMap map : GameMap.values()) {
            assertEquals(ReplayTest.summary(ReplayTest.play(map)), ReplayTest.summary(ReplayTest.play(map)));
        }
    }
}
