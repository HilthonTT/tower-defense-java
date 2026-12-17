package com.hilthongames.towerdefense.rules;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** The enemies of the waves that have started but are not on the map yet. */
final class Arrivals {
    private record Arrival(int tick, EnemyType type, int wave, Path path) {
    }

    private final GameMap map;
    /** In the order they come; their ticks only go up. */
    private final Deque<Arrival> waiting = new ArrayDeque<>();
    private int arrived;

    Arrivals(GameMap map) {
        this.map = map;
    }

    /**
     * Lines up a wave; the first enemy comes in the tick after this one and the
     * groups follow each other.
     */
    void schedule(int wave, int tick) {
        int at = tick + 1;
        for (Waves.Group group : Waves.groups(map, wave)) {
            List<Path> ways = map.ways(group.type(), wave);
            for (int i = 0; i < group.count(); i++) {
                waiting.add(new Arrival(at, group.type(), wave, ways.get(i % ways.size())));
                at += group.gap();
            }
        }
    }

    /** Puts the enemies that are due by this tick on the map. */
    void arrive(int tick, List<Enemy> enemies) {
        while (!waiting.isEmpty() && waiting.peek().tick() <= tick) {
            Arrival arrival = waiting.poll();
            enemies.add(new Enemy(arrived++, arrival.type(), Waves.health(arrival.type(), arrival.wave(), map),
                    arrival.path()));
        }
    }

    boolean isEmpty() {
        return waiting.isEmpty();
    }
}
