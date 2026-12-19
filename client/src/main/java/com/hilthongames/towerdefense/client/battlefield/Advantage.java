package com.hilthongames.towerdefense.client.battlefield;

import com.hilthongames.towerdefense.rules.Land;
import com.hilthongames.towerdefense.rules.Thing;

/** What is good about building somewhere, in words. */
public final class Advantage {
    private Advantage() {
    }

    /** @return empty when there is nothing special about this ground */
    public static String of(Land land, Thing bonus) {
        if (bonus == Thing.TARGET) {
            return "Firing spot: " + Thing.TARGET_DAMAGE + "% more damage";
        }
        if (bonus == Thing.WORKSHOP) {
            return "Workshop: " + Thing.WORKSHOP_DISCOUNT + "% cheaper";
        }
        return land.hill() ? "Hill: " + Land.HILL_RANGE + "% more range" : "";
    }
}
