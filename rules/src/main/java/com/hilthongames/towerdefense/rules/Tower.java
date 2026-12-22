package com.hilthongames.towerdefense.rules;

/** A tower on the map. */
public final class Tower {
    private final TowerType type;
    private final GameMap.Tile tile;
    private final Land land;
    private final Thing bonus;
    private int level = 1;
    private int spent;
    private int reload;
    /** What {@link #reload} started from at the last shot; an upgrade since then does not change it. */
    private int fullReload;
    private int stunned;
    private Path.Point aim;

    Tower(TowerType type, GameMap.Tile tile, GameMap map) {
        this.type = type;
        this.tile = tile;
        land = map.land(tile.x(), tile.y());
        bonus = map.bonus(tile);
        spent = cost(type, 1, bonus);
    }

    /** What a level costs on a tile with this bonus, which may be null. */
    public static int cost(TowerType type, int level, Thing bonus) {
        int cost = type.level(level).cost();
        return bonus == Thing.WORKSHOP ? cost * (100 - Thing.WORKSHOP_DISCOUNT) / 100 : cost;
    }

    /** The strength of a tower on this ground. */
    public static TowerType.Level strength(TowerType type, int level, Land land, Thing bonus) {
        TowerType.Level plain = type.level(level);
        return new TowerType.Level(cost(type, level, bonus),
                bonus == Thing.TARGET ? plain.damage() * (100 + Thing.TARGET_DAMAGE) / 100 : plain.damage(),
                plain.reload(),
                land.hill() ? plain.range() * (100 + Land.HILL_RANGE) / 100 : plain.range(),
                plain.splash());
    }

    void upgrade() {
        level++;
        spent += stats().cost();
    }

    /** Called once every tick. */
    boolean ready() {
        if (stunned > 0) {
            stunned--;
            return false;
        }
        if (reload > 0) {
            reload--;
        }
        return reload == 0;
    }

    void fireAt(Enemy enemy) {
        fullReload = stats().reload();
        reload = fullReload;
        aim = enemy.position();
    }

    void stun(int ticks) {
        stunned = ticks;
    }

    public TowerType type() {
        return type;
    }

    public GameMap.Tile tile() {
        return tile;
    }

    public Land land() {
        return land;
    }

    /** The special spot it stands on, or null. */
    public Thing bonus() {
        return bonus;
    }

    public int level() {
        return level;
    }

    public TowerType.Level stats() {
        return strength(type, level, land, bonus);
    }

    /** The strength after an upgrade; the same as now at the highest level. */
    public TowerType.Level nextStats() {
        return strength(type, Math.min(level + 1, type.maxLevel()), land, bonus);
    }

    /** Gold returned when sold: 70% of everything spent on it. */
    public int sellValue() {
        return spent * 70 / 100;
    }

    /** Where it last shot, or null when it has not fired yet. */
    public Path.Point aim() {
        return aim;
    }

    /** Ticks until it can fire again. */
    public int reload() {
        return reload;
    }

    /** Ticks it has been loading since its last shot; a very large number when it has not fired yet. */
    public int sinceShot() {
        return aim == null ? Integer.MAX_VALUE : fullReload - reload;
    }

    public boolean stunned() {
        return stunned > 0;
    }
}
