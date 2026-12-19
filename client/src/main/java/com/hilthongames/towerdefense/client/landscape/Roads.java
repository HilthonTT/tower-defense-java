package com.hilthongames.towerdefense.client.landscape;

import com.hilthongames.towerdefense.client.graphics.Drawing;
import com.hilthongames.towerdefense.client.graphics.Tiles;
import com.hilthongames.towerdefense.client.graphics.Track;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.Land;
import com.hilthongames.towerdefense.rules.Path;
import java.util.Random;
import javafx.geometry.Point2D;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;

/** The curved roads of a map, with their tracks and dents. */
final class Roads {
    private static final double HALF_WIDTH = 57; // without the bumps along the edge

    private final GraphicsContext g;
    private final GameMap map;
    private final Areas areas;
    private final Random random;

    Roads(GraphicsContext g, GameMap map, Areas areas, Random random) {
        this.g = g;
        this.map = map;
        this.areas = areas;
        this.random = random;
    }

    void draw() {
        g.setFill(Color.rgb(255, 255, 255, 0.28));
        road(6);
        g.fill();
        surface(50);
        g.save();
        areas.outline(Land::sandy, 53, 0, 0);
        g.clip();
        surface(257);
        g.restore();
        g.save();
        road(-8);
        g.clip();
        for (int i = 0; i < 60; i++) {
            Path path = map.roads().get(random.nextInt(map.roads().size())).path();
            Point2D p = Track.point(path, random.nextInt(path.length()));
            g.setGlobalAlpha(0.25 + random.nextDouble() * 0.4);
            Drawing.turned(g, random.nextInt(7) == 0 ? Tiles.CRATER : Tiles.SPECKS, p.getX() + random.nextInt(90) - 45,
                    p.getY() + random.nextInt(90) - 45, 34 + random.nextInt(34), random.nextInt(360));
        }
        g.setGlobalAlpha(1);
        for (GameMap.Road road : map.roads()) {
            tracks(road.path());
        }
        g.restore();
    }

    private void surface(int picture) {
        Color color = Tiles.get(picture).getPixelReader().getColor(64, 64);
        g.setFill(color.deriveColor(0, 1.05, 0.84, 1));
        road(0);
        g.fill();
        g.setFill(color);
        road(-4);
        g.fill();
    }

    /** The shape of all roads together. */
    private void road(double wider) {
        g.beginPath();
        for (GameMap.Road road : map.roads()) {
            Path path = road.path();
            for (int at = 0; at <= path.length(); at += 90) {
                Point2D p = Track.point(path, at);
                areas.circle(p.getX(), p.getY(), HALF_WIDTH + wider);
            }
            for (int i = 1; i < path.corners().size() - 1; i++) {
                roundInside(path.corners().get(i - 1), path.corners().get(i), path.corners().get(i + 1), wider);
            }
        }
    }

    /** Rounds the inner side of a bend. */
    private void roundInside(Path.Point before, Path.Point corner, Path.Point after, double wider) {
        double inX = Integer.signum(corner.x() - before.x());
        double inY = Integer.signum(corner.y() - before.y());
        double outX = Integer.signum(after.x() - corner.x());
        double outY = Integer.signum(after.y() - corner.y());
        double edge = HALF_WIDTH + wider - 1;
        double x = Drawing.pixel(corner.x()) + (outX - inX) * edge;
        double y = Drawing.pixel(corner.y()) + (outY - inY) * edge;
        double round = 44;
        double[] a = { x - inX * round, y - inY * round };
        double[] b = { x + outX * round, y + outY * round };
        boolean swap = inX * outY - inY * outX < 0;
        double[] from = swap ? b : a;
        double[] to = swap ? a : b;
        g.moveTo(Drawing.pixel(corner.x()), Drawing.pixel(corner.y()));
        g.lineTo(to[0], to[1]);
        g.quadraticCurveTo(x, y, from[0], from[1]);
        g.closePath();
    }

    private void tracks(Path path) {
        g.setStroke(Color.rgb(40, 25, 10, 0.09));
        g.setLineWidth(7);
        g.setLineCap(StrokeLineCap.ROUND);
        for (int offset : new int[] { -19, 19 }) {
            g.beginPath();
            for (int at = 0; at <= path.length(); at += 120) {
                Point2D p = Track.point(path, at);
                double side = Track.heading(path, at) + Math.PI / 2;
                double x = p.getX() + Math.cos(side) * offset;
                double y = p.getY() + Math.sin(side) * offset;
                if (at == 0) {
                    g.moveTo(x, y);
                } else {
                    g.lineTo(x, y);
                }
            }
            g.stroke();
        }
    }
}
