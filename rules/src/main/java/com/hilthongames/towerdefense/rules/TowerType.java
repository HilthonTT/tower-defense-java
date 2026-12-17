package com.hilthongames.towerdefense.rules;

import java.util.List;

/**
 * The towers and their strength at each level. Distances are in thousandths of
 * a tile, times in ticks.
 */
public enum TowerType {
    GUNNER("Gunner", "Fast and cheap. Hits everything.", true, true, 180, List.of(
            new Level(60, 8, 12, 2600, 0),
            new Level(50, 15, 11, 2800, 0),
            new Level(110, 27, 9, 3100, 0))),
    CANNON("Cannon", "Shells hit a small area. Ground only.", true, false, 130, List.of(
            new Level(100, 30, 55, 2800, 700),
            new Level(90, 56, 50, 3000, 800),
            new Level(180, 105, 45, 3200, 950))),
    TWIN("Twin cannon", "Breaks heavy armour. Ground only.", false, false, 150, List.of(
            new Level(180, 100, 60, 3200, 0),
            new Level(160, 200, 56, 3500, 0),
            new Level(320, 400, 50, 3800, 0))),
    ROCKET("Rocket launcher", "Long range, large blast. Hits everything.", false, true, 80, List.of(
            new Level(220, 70, 80, 4200, 1000),
            new Level(190, 130, 74, 4600, 1150),
            new Level(360, 240, 66, 5100, 1350)));

    /**
     * @param cost   gold to build (level 1) or to upgrade to this level
     * @param splash radius around the hit that also takes damage; 0 for none
     */
    public record Level(int cost, int damage, int reload, int range, int splash) {
    }

    private final String title;
    private final String description;
    private final boolean starter;
    private final boolean hitsAir;
    private final int shotSpeed;
    private final List<Level> levels;

    TowerType(String title, String description, boolean starter, boolean hitsAir, int shotSpeed, List<Level> levels) {
        this.title = title;
        this.description = description;
        this.starter = starter;
        this.hitsAir = hitsAir;
        this.shotSpeed = shotSpeed;
        this.levels = levels;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    /** Available to everyone; the others are unlocked in the shop. */
    public boolean starter() {
        return starter;
    }

    public boolean hitsAir() {
        return hitsAir;
    }

    int shotSpeed() {
        return shotSpeed;
    }

    public int maxLevel() {
        return levels.size();
    }

    /** @param level from 1 */
    public Level level(int level) {
        return levels.get(level - 1);
    }
}
