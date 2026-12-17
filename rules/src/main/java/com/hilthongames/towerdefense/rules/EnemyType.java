package com.hilthongames.towerdefense.rules;

/**
 * The attackers. Speed is in thousandths of a tile per tick; armour is taken
 * off every hit.
 */
public enum EnemyType {
    SOLDIER(50, 20, 0, 5, 1, false),
    SCOUT(35, 34, 0, 5, 1, false),
    ROBOT(130, 17, 3, 9, 1, false),
    TANK(480, 13, 8, 22, 3, false),
    HEAVY_TANK(1500, 10, 20, 60, 5, false),
    PLANE(110, 26, 0, 10, 1, true),
    BOMBER(500, 17, 5, 30, 3, true),
    /** The boss: its gun knocks out a tower for a while. */
    JUGGERNAUT(2600, 8, 15, 150, 10, false);

    final int health;
    final int speed;
    final int armour;
    final int gold;
    final int lives;

    private final boolean flying;

    EnemyType(int health, int speed, int armour, int gold, int lives, boolean flying) {
        this.health = health;
        this.speed = speed;
        this.armour = armour;
        this.gold = gold;
        this.lives = lives;
        this.flying = flying;
    }

    /**
     * Flies straight from the entrance to the exit, and only some towers can hit
     * it.
     */
    public boolean flying() {
        return flying;
    }
}
