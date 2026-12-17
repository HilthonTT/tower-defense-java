package com.hilthongames.towerdefense.rules;

/**
 * One thing the player did. A list of these replays a whole game.
 *
 * @param tick  when it happened
 * @param x     the tile, for everything except NEXT_WAVE
 * @param tower what to build; only for BUILD
 */
public record Action(int tick, Type type, int x, int y, TowerType tower) {
    public enum Type {
        BUILD, UPGRADE, SELL, CLEAR, NEXT_WAVE
    }

    public static Action build(int tick, int x, int y, TowerType tower) {
        return new Action(tick, Type.BUILD, x, y, tower);
    }

    public static Action upgrade(int tick, int x, int y) {
        return new Action(tick, Type.UPGRADE, x, y, null);
    }

    public static Action sell(int tick, int x, int y) {
        return new Action(tick, Type.SELL, x, y, null);
    }

    /** Removes a tree or a rock. */
    public static Action clear(int tick, int x, int y) {
        return new Action(tick, Type.CLEAR, x, y, null);
    }

    public static Action nextWave(int tick) {
        return new Action(tick, Type.NEXT_WAVE, 0, 0, null);
    }
}
