package com.hilthongames.towerdefense.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class MapLayoutTest {
    private static final String ROW = ".".repeat(GameMap.WIDTH);
    private static final String PLAIN = (ROW + "\n").repeat(GameMap.HEIGHT);
    private static final List<GameMap.Road> ACROSS = List.of(road(1, -1, 6, 21, 6));

    private static GameMap.Road road(int fromWave, int... xy) {
        List<Path.Point> corners = new ArrayList<>();
        for (int i = 0; i < xy.length; i += 2) {
            corners.add(new Path.Point(xy[i] * GameMap.TILE, xy[i + 1] * GameMap.TILE));
        }
        return new GameMap.Road(new Path(corners), fromWave);
    }

    private static String withThing(int x, int y, char sign) {
        StringBuilder drawing = new StringBuilder(PLAIN);
        drawing.setCharAt(y * (GameMap.WIDTH + 1) + x, sign);
        return drawing.toString();
    }

    @Test
    void everyMapLoads() {
        for (GameMap map : GameMap.values()) {
            for (int y = 0; y < GameMap.HEIGHT; y++) {
                for (int x = 0; x < GameMap.WIDTH; x++) {
                    assertNotNull(map.land(x, y), map + " " + x + "," + y);
                }
            }
        }
    }

    @Test
    void roadIsTwoTilesWide() {
        MapLayout layout = new MapLayout(ACROSS, ACROSS, PLAIN, PLAIN);
        assertTrue(layout.isRoad(new GameMap.Tile(0, 5)));
        assertTrue(layout.isRoad(new GameMap.Tile(0, 6)));
        assertFalse(layout.isRoad(new GameMap.Tile(0, 4)));
        assertFalse(layout.isRoad(new GameMap.Tile(0, 7)));
    }

    @Test
    void refusesAShortDrawing() {
        // Used to leave tiles without land, and towers built there failed with a NullPointerException.
        String shortRow = PLAIN.replaceFirst("\\.\\n", "\n");
        assertThrows(IllegalArgumentException.class, () -> new MapLayout(ACROSS, ACROSS, shortRow, PLAIN));
        String missingRow = PLAIN.substring(ROW.length() + 1);
        assertThrows(IllegalArgumentException.class, () -> new MapLayout(ACROSS, ACROSS, PLAIN, missingRow));
    }

    @Test
    void refusesADiagonalRoad() {
        // Used to turn the whole rectangle around the diagonal into road.
        List<GameMap.Road> diagonal = List.of(road(1, -1, 0, 21, 12));
        assertThrows(IllegalArgumentException.class, () -> new MapLayout(diagonal, ACROSS, PLAIN, PLAIN));
    }

    @Test
    void refusesAnObstacleOnTheRoad() {
        // A tree on the road could be paid for and cleared, yet nothing could ever be built there.
        assertThrows(IllegalArgumentException.class, () -> new MapLayout(ACROSS, ACROSS, PLAIN, withThing(3, 6, 'T')));
    }

    @Test
    void campMayStandOnTheRoadAndIsNoLongerRoad() {
        MapLayout layout = new MapLayout(ACROSS, ACROSS, PLAIN, withThing(3, 6, 'H'));
        assertFalse(layout.isRoad(new GameMap.Tile(3, 6)));
    }

    @Test
    void refusesWaysThatOpenOnlyLater() {
        // The first wave used to fail with an ArithmeticException (division by zero) when it picked a way.
        List<GameMap.Road> late = List.of(road(4, -1, 6, 21, 6));
        assertThrows(IllegalArgumentException.class, () -> new MapLayout(late, ACROSS, PLAIN, PLAIN));
        assertThrows(IllegalArgumentException.class, () -> new MapLayout(ACROSS, late, PLAIN, PLAIN));
    }

    @Test
    void thingsComeInReadingOrderAndCannotBeChanged() {
        for (GameMap map : GameMap.values()) {
            Map<GameMap.Tile, Thing> things = map.things();
            List<GameMap.Tile> sorted = things.keySet().stream()
                    .sorted(Comparator.comparingInt(GameMap.Tile::y).thenComparingInt(GameMap.Tile::x)).toList();
            assertEquals(sorted, List.copyOf(things.keySet()), map.toString());
            assertThrows(UnsupportedOperationException.class, () -> things.remove(sorted.get(0)));
        }
    }
}
