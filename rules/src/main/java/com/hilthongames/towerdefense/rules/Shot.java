package com.hilthongames.towerdefense.rules;

/** A bullet, shell or rocket on its way. It follows its target. */
public final class Shot {
    private final TowerType tower;
    private final TowerType.Level stats;
    private final Path.Point from;
    private final Enemy target;
    private final int flightTime;
    private int ticksLeft;

    Shot(Tower source, Enemy target) {
        this.tower = source.type();
        this.stats = source.stats();
        this.from = source.tile().centre();
        this.target = target;
        flightTime = Math.max(1, Path.distance(from, target.position()) / tower.shotSpeed());
        ticksLeft = flightTime;
    }

    boolean landed() {
        return --ticksLeft <= 0;
    }

    /** The strength of the tower when it fired. */
    public TowerType.Level level() {
        return stats;
    }

    Enemy target() {
        return target;
    }

    public TowerType tower() {
        return tower;
    }

    public Path.Point from() {
        return from;
    }

    public Path.Point to() {
        return target.position();
    }

    public Enemy aimedAt() {
        return target;
    }

    /** From 0 at the tower to 1 at the target. */
    public double progress() {
        return 1 - (double) ticksLeft / flightTime;
    }
}
