package com.hilthongames.towerdefense.rules;

/**
 * Something that happened in the last tick, for effects on the screen. The
 * rules do not need it.
 */
public sealed interface Happening {
    record Fired(Tower tower, Enemy target) implements Happening {
    }

    record Hit(TowerType tower, Path.Point at) implements Happening {
    }

    record Killed(EnemyType type, Path.Point at, int gold) implements Happening {
    }

    /** A juggernaut knocked out a tower. */
    record Stunned(Tower tower, Path.Point from) implements Happening {
    }

    record Escaped(EnemyType type, int lives) implements Happening {
    }
}
