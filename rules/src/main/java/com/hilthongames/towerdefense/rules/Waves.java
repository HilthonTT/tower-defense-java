package com.hilthongames.towerdefense.rules;

import static com.hilthongames.towerdefense.rules.EnemyType.BOMBER;
import static com.hilthongames.towerdefense.rules.EnemyType.HEAVY_TANK;
import static com.hilthongames.towerdefense.rules.EnemyType.JUGGERNAUT;
import static com.hilthongames.towerdefense.rules.EnemyType.PLANE;
import static com.hilthongames.towerdefense.rules.EnemyType.ROBOT;
import static com.hilthongames.towerdefense.rules.EnemyType.SCOUT;
import static com.hilthongames.towerdefense.rules.EnemyType.SOLDIER;
import static com.hilthongames.towerdefense.rules.EnemyType.TANK;

import java.util.ArrayList;
import java.util.List;

/**
 * The attack plan. Every map follows the same one, plus extra enemies of its
 * own speciality. Enemies also get tougher
 * with each wave.
 */
public final class Waves {
    /**
     * @param gap ticks between two enemies; the groups of a wave come one after the
     *            other
     */
    public record Group(EnemyType type, int count, int gap) {
    }

    private static final List<List<Group>> ALL = List.of(
            List.of(new Group(SOLDIER, 8, 50)),
            List.of(new Group(SOLDIER, 14, 40)),
            List.of(new Group(SCOUT, 12, 35)),
            List.of(new Group(SOLDIER, 12, 30), new Group(ROBOT, 4, 60)),
            List.of(new Group(PLANE, 6, 60), new Group(SOLDIER, 10, 30)),
            List.of(new Group(ROBOT, 12, 45)),
            List.of(new Group(SCOUT, 25, 20)),
            List.of(new Group(TANK, 3, 120), new Group(SOLDIER, 15, 25)),
            List.of(new Group(PLANE, 12, 40), new Group(ROBOT, 8, 40)),
            List.of(new Group(JUGGERNAUT, 1, 200), new Group(TANK, 4, 90), new Group(SCOUT, 15, 20)),
            List.of(new Group(ROBOT, 25, 25)),
            List.of(new Group(BOMBER, 2, 150), new Group(PLANE, 10, 35)),
            List.of(new Group(TANK, 10, 70)),
            List.of(new Group(HEAVY_TANK, 2, 200), new Group(ROBOT, 20, 25)),
            List.of(new Group(SCOUT, 40, 12), new Group(TANK, 6, 60)),
            List.of(new Group(BOMBER, 5, 80), new Group(ROBOT, 15, 25)),
            List.of(new Group(HEAVY_TANK, 4, 140), new Group(TANK, 8, 60)),
            List.of(new Group(PLANE, 30, 18), new Group(BOMBER, 6, 60)),
            List.of(new Group(TANK, 18, 40), new Group(SCOUT, 30, 12)),
            List.of(new Group(JUGGERNAUT, 2, 300), new Group(HEAVY_TANK, 6, 100), new Group(BOMBER, 8, 50),
                    new Group(TANK, 12, 40)));

    public static final int COUNT = ALL.size();
    private static final int SPECIALITY_FROM = 6;
    private static final int SPECIALITY_EVERY = 3;
    private static final int SPECIALITY_HEALTH = 800;
    private static final int TOUGHER_PER_WAVE = 7;

    private Waves() {
    }

    /** @param wave from 1 to {@link #COUNT} */
    public static List<Group> groups(GameMap map, int wave) {
        if (wave < 1 || wave > COUNT) {
            throw new IllegalArgumentException("No wave " + wave + "; there are " + COUNT);
        }
        List<Group> groups = new ArrayList<>(ALL.get(wave - 1));
        if (map.speciality() != null && wave >= SPECIALITY_FROM && wave % SPECIALITY_EVERY == 0) {
            int count = Math.max(2, wave * SPECIALITY_HEALTH / map.speciality().health / 10);
            groups.add(new Group(map.speciality(), Math.min(count, 20), 35));
        }
        return groups;
    }

    public static int health(EnemyType type, int wave, GameMap map) {
        return type.health * (100 + TOUGHER_PER_WAVE * (wave - 1)) / 100 * map.toughness() / 100;
    }
}
