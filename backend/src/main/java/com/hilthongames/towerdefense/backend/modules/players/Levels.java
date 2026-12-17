package com.hilthongames.towerdefense.backend.modules.players;

/**
 * Level 2 needs 100 XP, level 3 another 200, level 4 another 300, and so on, up
 * to level 100.
 */
public final class Levels {
    public static final int MAX = 100;

    private Levels() {
    }

    public static long xpForLevel(final int level) {
        return 50L * level * (level - 1);
    }

    public static int levelFor(final long xp) {
        int level = 1;
        while (level < MAX && xp >= xpForLevel(level + 1)) {
            level++;
        }
        return level;
    }
}
