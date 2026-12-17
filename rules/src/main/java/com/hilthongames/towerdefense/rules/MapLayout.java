package com.hilthongames.towerdefense.rules;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The tiles of a map, read from its two drawings and its roads. It checks the
 * drawings as it reads them, so a broken map fails when it is loaded and not in
 * the middle of a game.
 */
final class MapLayout {
    private final Set<GameMap.Tile> roadTiles = new HashSet<>();
    private final Map<GameMap.Tile, Land> land = new HashMap<>();
    /** In reading order, row by row, so everyone walks through them the same way. */
    private final Map<GameMap.Tile, Thing> things;

    MapLayout(List<GameMap.Road> roads, List<GameMap.Road> airways, String land, String things) {
        List<String> landRows = rows("land", land);
        List<String> thingRows = rows("things", things);
        Map<GameMap.Tile, Thing> placed = new LinkedHashMap<>();
        for (int y = 0; y < GameMap.HEIGHT; y++) {
            for (int x = 0; x < GameMap.WIDTH; x++) {
                GameMap.Tile tile = new GameMap.Tile(x, y);
                this.land.put(tile, Land.of(landRows.get(y).charAt(x)));
                if (thingRows.get(y).charAt(x) != '.') {
                    placed.put(tile, Thing.of(thingRows.get(y).charAt(x)));
                }
            }
        }
        this.things = Collections.unmodifiableMap(placed);

        requireFirstWave("road", roads);
        requireFirstWave("airway", airways);
        for (GameMap.Road road : roads) {
            List<Path.Point> corners = road.path().corners();
            for (int i = 1; i < corners.size(); i++) {
                addRoad(corners.get(i - 1), corners.get(i));
            }
        }
        // The camp sits at the end of the road, and the enemies stop there.
        this.things.forEach((tile, thing) -> {
            if (thing == Thing.CAMP) {
                roadTiles.remove(tile);
            } else if (roadTiles.contains(tile)) {
                throw new IllegalArgumentException(thing.title() + " on the road at " + tile);
            }
        });
    }

    private static List<String> rows(String drawing, String text) {
        List<String> rows = text.lines().toList();
        if (rows.size() != GameMap.HEIGHT) {
            throw new IllegalArgumentException(
                    "The " + drawing + " drawing has " + rows.size() + " rows, not " + GameMap.HEIGHT);
        }
        for (int y = 0; y < rows.size(); y++) {
            if (rows.get(y).length() != GameMap.WIDTH) {
                throw new IllegalArgumentException("Row " + y + " of the " + drawing + " drawing has "
                        + rows.get(y).length() + " tiles, not " + GameMap.WIDTH);
            }
        }
        return rows;
    }

    /** Without one, the first wave would have no way in for these enemies. */
    private static void requireFirstWave(String kind, List<GameMap.Road> ways) {
        if (ways.stream().noneMatch(way -> way.fromWave() <= 1)) {
            throw new IllegalArgumentException("No " + kind + " is open from the first wave");
        }
    }

    /** Roads are two tiles wide, centred on the lines between tiles. */
    private void addRoad(Path.Point a, Path.Point b) {
        if (a.x() != b.x() && a.y() != b.y()) {
            throw new IllegalArgumentException("A road can only run straight across or down, not from " + a
                    + " to " + b);
        }
        int left = Math.floorDiv(Math.min(a.x(), b.x()), GameMap.TILE) - 1;
        int right = Math.floorDiv(Math.max(a.x(), b.x()), GameMap.TILE);
        int top = Math.floorDiv(Math.min(a.y(), b.y()), GameMap.TILE) - 1;
        int bottom = Math.floorDiv(Math.max(a.y(), b.y()), GameMap.TILE);
        for (int x = left; x <= right; x++) {
            for (int y = top; y <= bottom; y++) {
                roadTiles.add(new GameMap.Tile(x, y));
            }
        }
    }

    boolean isRoad(GameMap.Tile tile) {
        return roadTiles.contains(tile);
    }

    /** Outside the map, the land of the nearest tile. */
    Land land(int x, int y) {
        return land.get(new GameMap.Tile(Math.clamp(x, 0, GameMap.WIDTH - 1), Math.clamp(y, 0, GameMap.HEIGHT - 1)));
    }

    Thing thing(GameMap.Tile tile) {
        return things.get(tile);
    }

    Map<GameMap.Tile, Thing> things() {
        return things;
    }
}
