package com.hilthongames.towerdefense.rules;

/** An attacker on the map. */
public final class Enemy {
    /** A juggernaut fires this often, in ticks. */
    private static final int GUN_RELOAD = 270;

    private final int number;
    private final EnemyType type;
    private final int maxHealth;
    private final Path path;
    private int health;
    private int travelled;
    private int gun = GUN_RELOAD;
    private Path.Point position;

    Enemy(int number, EnemyType type, int maxHealth, Path path) {
        this.number = number;
        this.type = type;
        this.maxHealth = maxHealth;
        this.path = path;
        health = maxHealth;
        position = path.at(0);
    }

    public void move(boolean paved) {
        travelled += paved && !type.flying() ? type.speed * 5 / 4 : type.speed;
        position = path.at(travelled);
    }

    boolean arrived() {
        return travelled >= path.length();
    }

    /**
     * Distance still to go; towers shoot at the enemy that is closest to the end.
     */
    int remaining() {
        return path.length() - travelled;
    }

    void hit(int damage) {
        health -= Math.max(1, damage - type.armour);
    }

    /** True when its gun is loaded; counts down otherwise. */
    boolean gunReady() {
        return type == EnemyType.JUGGERNAUT && --gun <= 0;
    }

    void gunFired() {
        gun = GUN_RELOAD;
    }

    /** Counts up from 0 during a game, so each enemy can be told apart. */
    public int number() {
        return number;
    }

    public EnemyType type() {
        return type;
    }

    public int health() {
        return health;
    }

    public int maxHealth() {
        return maxHealth;
    }

    public boolean alive() {
        return health > 0;
    }

    public Path.Point position() {
        return position;
    }

    /**
     * Where it is on its way when it gets this much further, or was for a negative
     * distance.
     */
    public Path.Point position(int further) {
        return path.at(travelled + further);
    }
}
