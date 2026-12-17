package com.hilthongames.towerdefense.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

/**
 * Plays a whole scripted game on every map. The numbers were taken from the
 * rules before they were split into smaller classes; a change here means the
 * results changed, and {@link Game#RULES_VERSION} must go up with it.
 */
class ReplayTest {
    private static final Map<String, Integer> SEEN = new TreeMap<>();

    /** A simple player that uses every kind of action. */
    static Game play(GameMap map) {
        Game game = new Game(map, EnumSet.allOf(TowerType.class));
        TowerType[] order = { TowerType.GUNNER, TowerType.CANNON, TowerType.ROCKET, TowerType.TWIN };
        int built = 0;
        boolean sold = false;
        while (game.state() == Game.State.PLAYING) {
            int tick = game.currentTick();
            if (tick % 120 == 0) {
                List<Action> wishes = new ArrayList<>();
                GameMap.Tile spot = spotNextToRoad(game);
                if (spot != null) {
                    wishes.add(Action.build(tick, spot.x(), spot.y(), order[built % order.length]));
                }
                game.obstacles().keySet().stream().filter(tile -> game.gold() > 300 && tick % 1200 == 0)
                        .min(Comparator.comparingInt(GameMap.Tile::y).thenComparingInt(GameMap.Tile::x))
                        .ifPresent(tile -> wishes.add(Action.clear(tick, tile.x(), tile.y())));
                if (game.gold() > 400) {
                    for (Tower tower : game.towers()) {
                        wishes.add(Action.upgrade(tick, tower.tile().x(), tower.tile().y()));
                    }
                }
                for (Action wish : wishes) {
                    if (game.perform(wish) == Game.Answer.OK && wish.type() == Action.Type.BUILD) {
                        built++;
                    }
                }
            }
            if (!sold && game.wave() == 5 && !game.towers().isEmpty()) {
                Tower first = game.towers().iterator().next();
                game.perform(Action.sell(tick, first.tile().x(), first.tile().y()));
                sold = true;
            }
            if (game.canStartWave() && (game.enemies().isEmpty() || tick % 900 == 0)) {
                game.perform(Action.nextWave(tick));
            }
            game.tick();
            for (Happening happening : game.happenings()) {
                SEEN.merge(happening.getClass().getSimpleName(), 1, Integer::sum);
            }
        }
        return game;
    }

    private static GameMap.Tile spotNextToRoad(Game game) {
        for (int y = 0; y < GameMap.HEIGHT; y++) {
            for (int x = 0; x < GameMap.WIDTH; x++) {
                GameMap.Tile tile = new GameMap.Tile(x, y);
                if (game.canBuild(tile) && (game.map().isRoad(x - 1, y) || game.map().isRoad(x + 1, y)
                        || game.map().isRoad(x, y - 1) || game.map().isRoad(x, y + 1))) {
                    return tile;
                }
            }
        }
        return null;
    }

    static String summary(Game game) {
        return game.state() + " tick=" + game.currentTick() + " wave=" + game.wave() + " cleared="
                + game.wavesCleared() + " gold=" + game.gold() + " lives=" + game.lives() + " score=" + game.score()
                + " towers=" + game.towers().size();
    }

    @Test
    void sameResultsAsBefore() {
        StringBuilder all = new StringBuilder();
        for (GameMap map : GameMap.values()) {
            SEEN.clear();
            all.append(map).append(": ").append(summary(play(map))).append(' ').append(SEEN).append('\n');
        }
        assertEquals("""
                BORDERLAND: LOST tick=11082 wave=13 cleared=3 gold=88 lives=0 score=13200 towers=12 {Escaped=20, Fired=806, Hit=805, Killed=170, Stunned=6}
                FORK: LOST tick=4375 wave=5 cleared=0 gold=156 lives=0 score=1740 towers=2 {Escaped=20, Fired=130, Hit=129, Killed=26}
                OASIS: LOST tick=7684 wave=9 cleared=7 gold=54 lives=0 score=8390 towers=10 {Escaped=20, Fired=634, Hit=634, Killed=119}
                QUARRY: LOST tick=8124 wave=10 cleared=0 gold=118 lives=0 score=6710 towers=6 {Escaped=18, Fired=521, Hit=518, Killed=100}
                LAST_STAND: LOST tick=5338 wave=7 cleared=3 gold=68 lives=0 score=4500 towers=6 {Escaped=20, Fired=343, Hit=342, Killed=70}
                """, all.toString());
    }
}
