package com.hilthongames.towerdefense.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class PathTest {
    @Test
    void distanceDoesNotOverflowForFarApartPoints() {
        Path.Point a = new Path.Point(Integer.MAX_VALUE, 0);
        Path.Point b = new Path.Point(-1, 0);
        long dx = (long) Integer.MAX_VALUE + 1;
        assertEquals(dx * dx, a.distanceSquared(b));
    }

    @Test
    void refusesFewerThanTwoCorners() {
        assertThrows(IllegalArgumentException.class, () -> new Path(List.of(new Path.Point(0, 0))));
    }

    @Test
    void refusesTheSameCornerTwiceInARow() {
        // Used to divide by zero in at() as soon as an enemy walked it.
        List<Path.Point> corners = List.of(new Path.Point(0, 0), new Path.Point(0, 0), new Path.Point(1000, 0));
        assertThrows(IllegalArgumentException.class, () -> new Path(corners));
    }

    @Test
    void keepsItsOwnCopyOfTheCorners() {
        List<Path.Point> corners = new ArrayList<>(List.of(new Path.Point(0, 0), new Path.Point(3000, 0)));
        Path path = new Path(corners);
        corners.set(1, new Path.Point(9000, 0));
        assertEquals(new Path.Point(3000, 0), path.at(path.length()));
        assertThrows(UnsupportedOperationException.class, () -> path.corners().clear());
    }

    @Test
    void walksAlongCorners() {
        Path path = new Path(List.of(new Path.Point(0, 0), new Path.Point(2000, 0), new Path.Point(2000, 1000)));
        assertEquals(3000, path.length());
        assertEquals(new Path.Point(1500, 0), path.at(1500));
        assertEquals(new Path.Point(2000, 500), path.at(2500));
        assertEquals(new Path.Point(2000, 1000), path.at(99999));
        assertEquals(new Path.Point(0, 0), path.at(-5));
    }
}
