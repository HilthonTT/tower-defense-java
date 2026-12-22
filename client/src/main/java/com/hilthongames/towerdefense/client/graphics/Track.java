package com.hilthongames.towerdefense.client.graphics;

import java.util.function.IntFunction;

import com.hilthongames.towerdefense.rules.Enemy;
import com.hilthongames.towerdefense.rules.EnemyType;
import com.hilthongames.towerdefense.rules.Path;
import com.hilthongames.towerdefense.rules.Shot;

import javafx.geometry.Point2D;

/**
 * Turns the straight lines of the rules into flowing ones for the screen:
 * corners become curves, and enemies spread
 * over the width of the road instead of walking in single file.
 */
public final class Track {
    private static final int CURVE = 800; // how far before and after a corner the bend reaches
    private static final int LOOK = 300;

    private Track() {
    }

    public static Point2D point(Path path, int travelled) {
        return smooth(further -> path.at(travelled + further));
    }

    /** The direction of travel in radians. */
    public static double heading(Path path, int travelled) {
        return angle(point(path, travelled - LOOK), point(path, travelled + LOOK));
    }

    public static double heading(Enemy enemy) {
        return angle(smooth(f -> enemy.position(f - LOOK)), smooth(f -> enemy.position(f + LOOK)));
    }

    public static Point2D position(Enemy enemy) {
        Point2D middle = smooth(enemy::position);
        double side = heading(enemy) + Math.PI / 2;
        double offset = offset(enemy.type(), enemy.number());
        return middle.add(Math.cos(side) * offset, Math.sin(side) * offset);
    }

    /** Where a shot is now, on its way to where its target appears on the screen. */
    public static Point2D position(Shot shot) {
        Point2D from = Drawing.point(shot.from());
        return from.add(position(shot.aimedAt()).subtract(from).multiply(shot.progress()));
    }

    /**
     * Sideways, in pixels. Where there are two ways in, enemies take turns, so one way gets only even numbers;
     * hence the halving before choosing between two sides.
     */
    static double offset(EnemyType type, int number) {
        return switch (type) {
            case SOLDIER, SCOUT, ROBOT -> number * 17 % 45 - 22;
            case TANK, HEAVY_TANK -> number / 2 % 2 * 14 - 7;
            case PLANE -> (number % 3 - 1) * 40;
            case BOMBER -> number / 2 % 2 * 50 - 25;
            case JUGGERNAUT -> 0;
        };
    }

    /** The direction from one place to another, in radians. */
    public static double angle(Point2D from, Point2D to) {
        return Math.atan2(to.getY() - from.getY(), to.getX() - from.getX());
    }

    private static Point2D smooth(final IntFunction<Path.Point> near) {
        double x = 0;
        double y = 0;

        for (int step = -2; step <= 2; step++) {
            Path.Point p = near.apply(step * CURVE / 2);
            x += p.x();
            y += p.y();
        }

        return new Point2D(x / 5 * Tiles.SIZE / 1000, y / 5 * Tiles.SIZE / 1000);
    }
}
