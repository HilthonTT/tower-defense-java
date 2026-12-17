package com.hilthongames.towerdefense.rules;

import java.util.List;

/** A line with corners, in thousandths of a tile. */
public final class Path {
    public record Point(int x, int y) {
        long distanceSquared(Point other) {
            long dx = x - other.x;
            long dy = y - other.y;
            return dx * dx + dy * dy;
        }
    }

    private final List<Point> corners;
    private final int[] lengths;
    private final int length;

    Path(List<Point> corners) {
        this.corners = corners;
        lengths = new int[corners.size() - 1];
        int total = 0;

        for (int i = 0; i < lengths.length; i++) {
            lengths[i] = distance(corners.get(i), corners.get(i + 1));
            total += lengths[i];
        }

        length = total;
    }

    public int length() {
        return length;
    }

    public List<Point> corners() {
        return corners;
    }

    /** The place after travelling this far. */
    public Point at(int travelled) {
        int rest = Math.max(0, travelled);
        for (int i = 0; i < lengths.length; i++) {
            if (rest <= lengths[i] || i == lengths.length - 1) {
                Point a = corners.get(i);
                Point b = corners.get(i + 1);
                long part = Math.min(rest, lengths[i]);
                return new Point((int) (a.x() + (b.x() - a.x()) * part / lengths[i]),
                        (int) (a.y() + (b.y() - a.y()) * part / lengths[i]));
            }
            rest -= lengths[i];
        }
        throw new IllegalStateException("A path needs at least two corners");
    }

    /** Whole numbers only, so every computer gets exactly the same answer. */
    static int distance(Point a, Point b) {
        long square = a.distanceSquared(b);
        long root = (long) Math.sqrt((double) square);
        while (root * root > square) {
            root--;
        }
        while ((root + 1) * (root + 1) <= square) {
            root++;
        }
        return (int) root;
    }
}
