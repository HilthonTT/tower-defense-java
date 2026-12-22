package com.hilthongames.towerdefense.client.graphics;

import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.Path;
import javafx.geometry.Point2D;
import javafx.scene.canvas.GraphicsContext;

/** Sizes and small drawing helpers that every picture of the battlefield shares. */
public final class Drawing {
    /** The whole map, in points; everything is laid out in tiles of {@link Tiles#SIZE}. */
    public static final double WIDTH = GameMap.WIDTH * Tiles.SIZE;
    public static final double HEIGHT = GameMap.HEIGHT * Tiles.SIZE;

    private Drawing() {
    }

    /** From the thousandths of a tile that the rules count in to points. */
    public static double pixel(int rulesUnits) {
        return rulesUnits * Tiles.SIZE / 1000.0;
    }

    public static Point2D point(Path.Point rulesPoint) {
        return new Point2D(pixel(rulesPoint.x()), pixel(rulesPoint.y()));
    }

    /** A picture from the sheet around a middle point, turned clockwise. */
    public static void turned(GraphicsContext g, int picture, double x, double y, double size, double degrees) {
        g.save();
        g.translate(x, y);
        g.rotate(degrees);
        g.drawImage(Tiles.get(picture), -size / 2, -size / 2, size, size);
        g.restore();
    }
}
