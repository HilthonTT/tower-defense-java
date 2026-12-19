package com.hilthongames.towerdefense.client.landscape;

import com.hilthongames.towerdefense.client.graphics.Drawing;
import com.hilthongames.towerdefense.client.graphics.Tiles;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.Land;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Predicate;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;

/**
 * Areas of grass, sand and stone that flow into each other, and hills with a steep side. The shapes are made of many
 * overlapping circles and filled with Kenney's textures.
 */
final class Areas {
    private static final int SIZE = Tiles.SIZE;

    private final GraphicsContext g;
    private final GameMap map;

    Areas(GraphicsContext g, GameMap map) {
        this.g = g;
        this.map = map;
    }

    /** The most common land fills the whole map; the others lie on top of it. */
    void draw() {
        Land base = mostCommonLand();
        texture(base);
        for (Land land : new Land[] { Land.STONE, Land.GRASS, Land.SAND }) {
            if (land != base) {
                area(land);
            }
        }
    }

    private Land mostCommonLand() {
        Map<Land, Integer> count = new EnumMap<>(Land.class);
        for (int x = 0; x < GameMap.WIDTH; x++) {
            for (int y = 0; y < GameMap.HEIGHT; y++) {
                count.merge(flat(map.land(x, y)), 1, Integer::sum);
            }
        }
        return count.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
    }

    private static Land flat(Land land) {
        return land.grassy() ? Land.GRASS : land.sandy() ? Land.SAND : Land.STONE;
    }

    private void texture(Land land) {
        Image picture = Tiles.get(land.grassy() ? 157 : land.sandy() ? 160 : 159);
        for (int x = 0; x < GameMap.WIDTH; x++) {
            for (int y = 0; y < GameMap.HEIGHT; y++) {
                // A hair larger, so no line shows between two tiles.
                g.drawImage(picture, x * SIZE, y * SIZE, SIZE + 0.5, SIZE + 0.5);
            }
        }
    }

    private void area(Land land) {
        Predicate<Land> inside = other -> flat(other) == land;
        g.setFill(Color.rgb(40, 30, 10, 0.12));
        outline(inside, 57, 0, 2);
        g.fill();
        g.setFill(light(land));
        outline(inside, 55, 0, 0);
        g.fill();
        g.save();
        outline(inside, 50, 0, 0);
        g.clip();
        texture(land);
        g.restore();
    }

    private static Color light(Land land) {
        return land.grassy() ? Color.web("#4be38c") : land.sandy() ? Color.web("#fbf1d3") : Color.web("#a8bcc0");
    }

    /**
     * One shape around all tiles of this land, going a little beyond the map so the
     * edges close.
     */
    void outline(Predicate<Land> inside, double radius, double dx, double dy) {
        g.beginPath();
        for (int x = -1; x <= GameMap.WIDTH; x++) {
            for (int y = -1; y <= GameMap.HEIGHT; y++) {
                if (!inside.test(map.land(x, y))) {
                    continue;
                }
                // The same small shift every time, or the layers would not line up.
                double shiftX = Math.floorMod(x * 31 + y * 17, 11) - 5;
                double shiftY = Math.floorMod(x * 13 + y * 29, 11) - 5;
                double middleX = (x + 0.5) * SIZE + dx;
                double middleY = (y + 0.5) * SIZE + dy;
                circle(middleX + shiftX, middleY + shiftY, radius);
                // Fills the dents and gaps between the circles of neighbours.
                double flat = radius - 5;
                if (inside.test(map.land(x + 1, y))) {
                    box(middleX, middleY - flat, SIZE, 2 * flat);
                }
                if (inside.test(map.land(x, y + 1))) {
                    box(middleX - flat, middleY, 2 * flat, SIZE);
                }
            }
        }
    }

    /**
     * Runs the same way round as {@link #circle}; otherwise the two would cut holes
     * in each other.
     */
    private void box(double x, double y, double width, double height) {
        g.moveTo(x, y);
        g.lineTo(x, y + height);
        g.lineTo(x + width, y + height);
        g.lineTo(x + width, y);
        g.closePath();
    }

    void circle(double x, double y, double radius) {
        g.moveTo(x + radius, y);
        g.arc(x, y, radius, radius, 0, 360);
        g.closePath();
    }

    void drawHills() {
        for (Land land : new Land[] { Land.GRASS_HILL, Land.SAND_HILL, Land.STONE_HILL }) {
            Predicate<Land> inside = other -> other == land;
            g.setFill(Color.rgb(20, 20, 10, 0.2));
            outline(inside, 43, 9, 25);
            g.fill();
            Color side = land.grassy() ? Color.web("#8d5d33")
                    : land.sandy() ? Color.web("#b48f58")
                            : Color.web("#60757b");
            g.setFill(side);
            for (int down = 18; down >= 2; down -= 4) {
                outline(inside, 42, 0, down);
                g.fill();
            }
            g.setFill(side.deriveColor(0, 1, 1.2, 1));
            outline(inside, 42, 0, 5);
            g.fill();
            g.setFill(light(land).deriveColor(0, 0.9, 1.06, 1));
            outline(inside, 42, 0, 0);
            g.fill();
            g.save();
            outline(inside, 37, 0, 0);
            g.clip();
            texture(land);
            g.setFill(Color.rgb(255, 255, 255, 0.14));
            g.fillRect(0, 0, Drawing.WIDTH, Drawing.HEIGHT);
            g.restore();
        }
    }
}
