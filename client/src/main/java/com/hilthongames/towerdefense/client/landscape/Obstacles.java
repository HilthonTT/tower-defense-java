package com.hilthongames.towerdefense.client.landscape;

import com.hilthongames.towerdefense.client.graphics.Drawing;
import com.hilthongames.towerdefense.client.graphics.Tiles;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.Thing;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/** Trees, bushes and rocks, which stand in the way until they are cleared. */
public final class Obstacles {
    private static final int SIZE = Tiles.SIZE;

    private Obstacles() {
    }

    public static void draw(GraphicsContext g, GameMap map, GameMap.Tile tile, Thing thing) {
        int mix = Math.floorMod(tile.x() * 73 + tile.y() * 151, 360);
        int picture = switch (thing) {
            case TREE -> 130;
            case BUSH -> 131;
            case PLANT -> map.land(tile.x(), tile.y()).sandy() ? 134 : 132;
            case ROCK -> 136;
            case SMALL_ROCK -> mix % 2 == 0 ? 135 : 137;
            case TARGET, WORKSHOP, CAMP -> throw new IllegalArgumentException(thing + " is not an obstacle");
        };
        double size = (thing == Thing.TREE ? 78 : thing == Thing.ROCK ? 72 : 66) + mix % 10;
        double shadow = thing == Thing.TREE ? 70 : thing == Thing.ROCK ? 52 : 34;
        double x = (tile.x() + 0.5) * SIZE + mix % 7 - 3;
        double y = (tile.y() + 0.5) * SIZE + mix % 5 - 2;
        g.setFill(Color.rgb(20, 25, 10, 0.2));
        g.fillOval(x - shadow / 2 + 7, y - shadow / 2 + 9, shadow, shadow);
        Drawing.turned(g, picture, x, y, size, mix);
        if (thing == Thing.TREE) {
            Drawing.turned(g, 131, x + 27, y + 24, 52, mix + 90);
        } else if (thing == Thing.ROCK) {
            Drawing.turned(g, 135, x - 22, y + 22, 34, mix + 40);
        }
    }
}
