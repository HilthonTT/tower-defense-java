package com.hilthongames.towerdefense.rules;

/** What the ground of a tile is. */
public enum Land {
    GRASS('.', false), SAND(':', false), STONE('#', false),
    GRASS_HILL('^', true), SAND_HILL('A', true), STONE_HILL('M', true);

    /** Towers on a hill see this much further, in percent. */
    public static final int HILL_RANGE = 20;

    private final char sign;
    private final boolean hill;

    Land(char sign, boolean hill) {
        this.sign = sign;
        this.hill = hill;
    }

    static Land of(char sign) {
        for (Land land : values()) {
            if (land.sign == sign) {
                return land;
            }
        }
        throw new IllegalArgumentException("Unknown land: " + sign);
    }

    public boolean hill() {
        return hill;
    }

    public boolean grassy() {
        return this == GRASS || this == GRASS_HILL;
    }

    public boolean sandy() {
        return this == SAND || this == SAND_HILL;
    }
}
