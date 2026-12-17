package com.hilthongames.towerdefense.rules;

/** What stands or lies on a tile at the start. */
public enum Thing {
    TREE('T', "Tree", 45), BUSH('b', "Bush", 25), PLANT('p', "Plant", 20), ROCK('R', "Rock", 70),
    SMALL_ROCK('r', "Small rock", 40),
    /** A spot where towers do more damage. */
    TARGET('*', "Firing spot", 0),
    /** A spot where towers and upgrades cost less. */
    WORKSHOP('%', "Workshop", 0),
    /** The camp at the end of the road; nothing can be built on it. */
    CAMP('H', "Camp", 0);

    public static final int TARGET_DAMAGE = 30;
    public static final int WORKSHOP_DISCOUNT = 25;

    private final char sign;
    private final String title;
    private final int clearCost;

    Thing(char sign, String title, int clearCost) {
        this.sign = sign;
        this.title = title;
        this.clearCost = clearCost;
    }

    static Thing of(char sign) {
        for (Thing thing : values()) {
            if (thing.sign == sign) {
                return thing;
            }
        }
        throw new IllegalArgumentException("Unknown thing: " + sign);
    }

    public String title() {
        return title;
    }

    /** Stands in the way until the player pays to clear it. */
    public boolean obstacle() {
        return clearCost > 0;
    }

    public int clearCost() {
        return clearCost;
    }
}
