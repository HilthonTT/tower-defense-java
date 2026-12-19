package com.hilthongames.towerdefense.client.landscape;

import com.hilthongames.towerdefense.client.graphics.Drawing;
import com.hilthongames.towerdefense.client.graphics.Tiles;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.Land;
import com.hilthongames.towerdefense.rules.Thing;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.transform.Scale;

/** Draws the landscape of a map once: the land, the roads, the hills and what lies on them. */
public final class Ground {
    private static final int SIZE = Tiles.SIZE;
    private static final double PICTURE_WIDTH = 2 * 212; // double the size it is shown at, so it stays sharp
    private static final Map<GameMap, Image> PICTURES = new EnumMap<>(GameMap.class);

    private final GraphicsContext g;
    private final GameMap map;
    /** Always the same for one map, so it looks the same every time. */
    private final Random random;

    private Ground(GraphicsContext g, GameMap map) {
        this.g = g;
        this.map = map;
        random = new Random(map.id().hashCode());
    }

    public static void draw(GraphicsContext g, GameMap map) {
        new Ground(g, map).draw();
    }

    /** The whole map as a small picture, with its trees and rocks. */
    public static Image picture(GameMap map) {
        return PICTURES.computeIfAbsent(map, key -> {
            Canvas canvas = new Canvas(Drawing.WIDTH, Drawing.HEIGHT);
            draw(canvas.getGraphicsContext2D(), map);
            map.things().forEach((tile, thing) -> {
                if (thing.obstacle()) {
                    Obstacles.draw(canvas.getGraphicsContext2D(), map, tile, thing);
                }
            });
            SnapshotParameters small = new SnapshotParameters();
            small.setTransform(new Scale(PICTURE_WIDTH / Drawing.WIDTH, PICTURE_WIDTH / Drawing.WIDTH));
            return canvas.snapshot(small, null);
        });
    }

    private void draw() {
        Areas areas = new Areas(g, map);
        areas.draw();
        scatter();
        new Roads(g, map, areas, random).draw();
        areas.drawHills();
        map.things().forEach((tile, thing) -> {
            if (thing == Thing.TARGET || thing == Thing.WORKSHOP) {
                spot(tile, thing);
            }
        });
        camp();
        shadeEdges();
    }

    /** Pebbles, dents and tufts that mean nothing for the game. */
    private void scatter() {
        for (int i = 0; i < 70; i++) {
            double x = random.nextDouble() * Drawing.WIDTH;
            double y = random.nextDouble() * Drawing.HEIGHT;
            g.setGlobalAlpha(0.35 + random.nextDouble() * 0.5);
            Drawing.turned(g, Tiles.SPECKS, x, y, 40 + random.nextInt(40), random.nextInt(360));
        }
        g.setGlobalAlpha(1);
        for (int i = 0; i < 46; i++) {
            double x = random.nextDouble() * Drawing.WIDTH;
            double y = random.nextDouble() * Drawing.HEIGHT;
            Land land = map.land((int) (x / SIZE), (int) (y / SIZE));
            Drawing.turned(g, land.grassy() ? 132 : land.sandy() ? 135 : 137, x, y, 17 + random.nextInt(9),
                    random.nextInt(360));
        }
    }

    private void spot(GameMap.Tile tile, Thing thing) {
        double x = tile.x() * SIZE;
        double y = tile.y() * SIZE;
        Color color = thing == Thing.TARGET ? Color.web("#e74c3c") : Color.web("#f5c518");
        g.setFill(color.deriveColor(0, 1, 1, 0.45));
        g.fillRoundRect(x + 4, y + 4, SIZE - 8, SIZE - 8, 10, 10);
        g.setStroke(color.deriveColor(0, 1, 0.8, 0.9));
        g.setLineWidth(3);
        g.strokeRoundRect(x + 4, y + 4, SIZE - 8, SIZE - 8, 10, 10);
        // The sign itself is faint, so it goes on three times.
        for (int i = 0; i < 3; i++) {
            g.drawImage(Tiles.get(thing == Thing.TARGET ? 18 : 16), x - 6, y - 6, SIZE + 12, SIZE + 12);
        }
    }

    private void camp() {
        map.things().entrySet().stream().filter(e -> e.getValue() == Thing.CAMP).map(Map.Entry::getKey)
                .min((a, b) -> a.x() + a.y() - b.x() - b.y()).ifPresent(tile -> {
                    double x = (tile.x() + 1) * SIZE;
                    double y = (tile.y() + 1) * SIZE;
                    g.setFill(Color.rgb(20, 20, 10, 0.25));
                    g.fillRoundRect(x - 60, y - 54, 130, 130, 30, 30);
                    Drawing.turned(g, 181, x, y, 156, 0);
                    g.setFill(Color.rgb(20, 20, 10, 0.2));
                    g.fillOval(x - 34, y - 28, 78, 78);
                    Drawing.turned(g, 133, x, y, 76, 0);
                    for (int corner = 0; corner < 4; corner++) {
                        double angle = Math.PI / 4 + corner * Math.PI / 2;
                        Drawing.turned(g, corner % 2 == 0 ? 180 : 183, x + Math.cos(angle) * 58, y + Math.sin(angle) * 58, 34,
                                corner * 20);
                    }
                    // A flag, so it is clear what has to be defended.
                    g.setStroke(Color.web("#43290f"));
                    g.setLineWidth(4);
                    g.strokeLine(x, y, x, y - 46);
                    g.setFill(Color.web("#e74c3c"));
                    g.fillPolygon(new double[] { x + 1, x + 34, x + 1 }, new double[] { y - 47, y - 36, y - 25 }, 3);
                });
    }

    private void shadeEdges() {
        g.setFill(new RadialGradient(0, 0, 0.5, 0.5, 0.75, true, CycleMethod.NO_CYCLE,
                new Stop(0.6, Color.TRANSPARENT), new Stop(1, Color.rgb(10, 25, 20, 0.35))));
        g.fillRect(0, 0, Drawing.WIDTH, Drawing.HEIGHT);
    }
}
