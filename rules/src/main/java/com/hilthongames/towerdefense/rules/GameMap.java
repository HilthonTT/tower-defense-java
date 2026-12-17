package com.hilthongames.towerdefense.rules;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The maps, 20 tiles wide and 13 high. Each has two drawings: the land (signs
 * in {@link Land}) and what stands on it
 * (signs in {@link Thing}, a dot for nothing). Roads are two tiles wide; the
 * corners of a road lie on the lines
 * between tiles. After changing a map, raise {@link Game#RULES_VERSION}.
 */
public enum GameMap {
    BORDERLAND("borderland", "Borderland", "Meadows give way to desert. A good place to start.", "Easy", 100, 300, null,
            List.of(road(1, new int[][] { { 2, 14 }, { 2, 8 }, { 7, 8 }, { 7, 2 }, { 13, 2 }, { 13, 9 }, { 21, 9 } })),
            List.of(road(1, new int[][] { { -1, 5 }, { 21, 5 } })), """
                    ...........:::::::::
                    ...........:::::::::
                    ..^^.......:::::::::
                    .^^^^......:::::AA::
                    .^^^.......::::AAAA:
                    ...........::::AAAA:
                    ..........::::::AA::
                    ..........::::::::::
                    ..........::::::::::
                    ..........::::::::::
                    ........##::::::::::
                    .......###::::::::::
                    ........#:::::::::::
                    """, """
                    ..........b%r.......
                    .....r.........p....
                    ..............R.....
                    ........*...........
                    ..pb......b........p
                    .....%.........p....
                    .........b..........
                    T..........p..*.....
                    ....................
                    ...*p...............
                    .....r..........%...
                    .........R..r.......
                    .....p............p.
                    """),

    FORK("fork", "The Fork", "One road becomes two. Which side will you hold?", "Medium", 105, 320, EnemyType.SCOUT,
            List.of(road(1,
                    new int[][] { { -1, 6 }, { 4, 6 }, { 4, 3 }, { 11, 3 }, { 11, 6 }, { 15, 6 }, { 15, 10 },
                            { 21, 10 } }),
                    road(1, new int[][] { { -1, 6 }, { 4, 6 }, { 4, 10 }, { 11, 10 }, { 11, 6 }, { 15, 6 }, { 15, 10 },
                            { 21, 10 } })),
            List.of(road(1, new int[][] { { 8, -1 }, { 21, 10 } })), """
                    ....................
                    ....................
                    ................^^^^
                    ................^^^^
                    ................^^^^
                    .....#####..........
                    .....#MMM#..........
                    .....#MMM#......::::
                    ......###.......::::
                    ................::::
                    ................::::
                    ###.............::::
                    ###.............::::
                    """, """
                    p...................
                    .......b%.......p.r.
                    ....................
                    ....................
                    .p*.........%.T.....
                    .....rr..........T.r
                    ....................
                    ........R...........
                    ..r..*.r....b*......
                    ....................
                    .rr.................
                    .............T..%...
                    ..r......T..r.......
                    """),

    OASIS("oasis", "Oasis", "A long spiral to the camp in the green. A second way in opens at wave 8.", "Medium", 125,
            320, EnemyType.PLANE,
            List.of(road(1, new int[][] { { -1, 2 }, { 16, 2 }, { 16, 11 }, { 3, 11 }, { 3, 6 }, { 10, 6 } }),
                    road(8, new int[][] { { 21, 7 }, { 16, 7 }, { 16, 11 }, { 3, 11 }, { 3, 6 }, { 10, 6 } })),
            List.of(road(1, new int[][] { { 21, 0 }, { 4, 3 }, { 3, 8 }, { 10, 6 } }),
                    road(8, new int[][] { { -1, 12 }, { 17, 9 }, { 17, 4 }, { 10, 6 } })),
            """
                    ::::::::::::::::::::
                    ::::::::::::::::::::
                    ::::::::::::::::::AA
                    :::::::::::::::::AAA
                    ::::::........::::AA
                    :::::..........:::::
                    :::::..........:::::
                    :::::.......^^.:::::
                    ::::::......^^::::::
                    ::::::::::::::::::::
                    ::::::::::::::::::##
                    :::::::::::::::::###
                    ::::::::::::::::::##
                    """, """
                    ..%..p....r......R..
                    .................p.r
                    ....................
                    ..............*.....
                    ......%T....r.......
                    ..........HH.T.....r
                    ..........HH........
                    ......b.............
                    ....*..r....p....*..
                    .p.....p..p......p..
                    .r..................
                    .................R..
                    ......%p..........b.
                    """),

    QUARRY("crossing", "Quarry Crossing", "The road crosses itself, and from wave 6 more come from the east.", "Hard",
            135, 340, EnemyType.TANK,
            List.of(road(1, new int[][] { { -1, 4 }, { 14, 4 }, { 14, 10 }, { 6, 10 }, { 6, -1 } }),
                    road(6, new int[][] { { 21, 7 }, { 14, 7 }, { 14, 10 }, { 6, 10 }, { 6, -1 } })),
            List.of(road(1, new int[][] { { 21, 12 }, { 6, -1 } })), """
                    #########MMMM##...^.
                    #########MMMM##..^^^
                    ###############...^.
                    #################..#
                    ####################
                    ####################
                    ########MMMM########
                    ########MMMM########
                    .....###############
                    .....###############
                    ......##############
                    .....###############
                    .....###############
                    """, """
                    ...r......rr..r....p
                    R........r.......b.p
                    ....*........r......
                    ....................
                    ...................b
                    .r.....*....*...r...
                    .b..................
                    ....................
                    .......R..%.........
                    ...............%rr..
                    .b..................
                    .......%R.....r.....
                    r.............R.....
                    """),

    LAST_STAND("last-stand", "Last Stand", "Your base is in the middle. From wave 4 they come from both sides.",
            "Very hard", 125, 380, EnemyType.ROBOT,
            List.of(road(1, new int[][] { { -1, 2 }, { 6, 2 }, { 6, 6 }, { 2, 6 }, { 2, 11 }, { 10, 11 }, { 10, 7 } }),
                    road(4, new int[][] { { 21, 10 }, { 14, 10 }, { 14, 6 }, { 18, 6 }, { 18, 1 }, { 10, 1 },
                            { 10, 5 } })),
            List.of(road(1, new int[][] { { -1, 12 }, { 10, 6 } }), road(1, new int[][] { { 21, 0 }, { 10, 6 } })), """
                    .......######:::::::
                    .......######:::::::
                    ........#####:::::::
                    .^^^^..####MM:::::::
                    .^^^^..####MM:::::::
                    .......####M#:::::::
                    .......#M####:::::::
                    .......MM####::AAAA:
                    .......MM####::AAAA:
                    .......#M###::::::::
                    .......######:::::::
                    .......######:::::::
                    ........#####:::::::
                    """, """
                    .p.T%p.r............
                    ....................
                    ...........*....p...
                    %.b.b..rr..r....%...
                    T.............p.....
                    .........HH.........
                    .......r.HH.........
                    ...*................
                    ............*.......
                    p...b...............
                    ....................
                    ...........b.....p..
                    ........RR.......r..
                    """);

    public static final int WIDTH = 20;
    public static final int HEIGHT = 13;
    static final int TILE = 1000;

    /** A square of the map. */
    public record Tile(int x, int y) {
        public Path.Point centre() {
            return new Path.Point(x * TILE + TILE / 2, y * TILE + TILE / 2);
        }
    }

    /** A way in for the enemy. @param fromWave the first wave that uses it */
    public record Road(Path path, int fromWave) {
    }

    private final String id;
    private final String title;
    private final String description;
    private final String difficulty;
    private final int toughness;
    private final int startGold;
    private final EnemyType speciality;
    private final List<Road> roads;
    private final List<Road> airways;
    private final Set<Tile> roadTiles = new HashSet<>();
    private final Map<Tile, Land> land = new HashMap<>();
    private final Map<Tile, Thing> things = new HashMap<>();

    /**
     * @param toughness  enemy health in percent
     * @param speciality an enemy that comes in extra numbers on this map, or null
     */
    GameMap(String id, String title, String description, String difficulty, int toughness, int startGold,
            EnemyType speciality, List<Road> roads, List<Road> airways, String land, String things) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.difficulty = difficulty;
        this.toughness = toughness;
        this.startGold = startGold;
        this.speciality = speciality;
        this.roads = roads;
        this.airways = airways;
        List<String> landRows = land.lines().toList();
        List<String> thingRows = things.lines().toList();
        for (int y = 0; y < landRows.size(); y++) {
            for (int x = 0; x < landRows.get(y).length(); x++) {
                Tile tile = new Tile(x, y);
                this.land.put(tile, Land.of(landRows.get(y).charAt(x)));
                if (thingRows.get(y).charAt(x) != '.') {
                    this.things.put(tile, Thing.of(thingRows.get(y).charAt(x)));
                }
            }
        }
        for (Road road : roads) {
            List<Path.Point> corners = road.path().corners();
            for (int i = 1; i < corners.size(); i++) {
                addRoad(corners.get(i - 1), corners.get(i));
            }
        }
        this.things.forEach((tile, thing) -> {
            if (thing == Thing.CAMP) {
                roadTiles.remove(tile);
            }
        });
    }

    private static Road road(int fromWave, int[][] corners) {
        return new Road(new Path(Arrays.stream(corners).map(c -> new Path.Point(c[0] * 1000, c[1] * 1000)).toList()),
                fromWave);
    }

    private void addRoad(Path.Point a, Path.Point b) {
        for (int x = Math.min(a.x(), b.x()) / 1000 - 1; x <= Math.max(a.x(), b.x()) / 1000; x++) {
            for (int y = Math.min(a.y(), b.y()) / 1000 - 1; y <= Math.max(a.y(), b.y()) / 1000; y++) {
                roadTiles.add(new Tile(x, y));
            }
        }
    }

    public static Optional<GameMap> byId(String id) {
        return Arrays.stream(values()).filter(map -> map.id.equals(id)).findFirst();
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    /** A word for the player, such as Easy. */
    public String difficulty() {
        return difficulty;
    }

    int toughness() {
        return toughness;
    }

    public int startGold() {
        return startGold;
    }

    EnemyType speciality() {
        return speciality;
    }

    public List<Road> roads() {
        return roads;
    }

    public List<Road> airways() {
        return airways;
    }

    /** The ways in that enemies of this kind use during a wave; they take turns. */
    public List<Path> ways(EnemyType type, int wave) {
        return (type.flying() ? airways : roads).stream().filter(road -> road.fromWave() <= wave).map(Road::path)
                .toList();
    }

    /**
     * True when a road is used for the first time in this wave, after the first.
     */
    public boolean opensRoad(int wave) {
        return wave > 1 && roads.stream().anyMatch(road -> road.fromWave() == wave);
    }

    /**
     * Also answers for tiles just outside the map, where a road enters or leaves.
     */
    public boolean isRoad(int x, int y) {
        return roadTiles.contains(new Tile(x, y));
    }

    /** Roads through sand are paved, and vehicles and soldiers are faster there. */
    public boolean isPaved(Path.Point point) {
        return land(Math.floorDiv(point.x(), TILE), Math.floorDiv(point.y(), TILE)).sandy();
    }

    /** Outside the map, the land of the nearest tile. */
    public Land land(int x, int y) {
        return land.get(new Tile(Math.clamp(x, 0, WIDTH - 1), Math.clamp(y, 0, HEIGHT - 1)));
    }

    public Map<Tile, Thing> things() {
        return new HashMap<>(things);
    }

    /**
     * What is special about building here, or null: {@link Thing#TARGET} or
     * {@link Thing#WORKSHOP}.
     */
    public Thing bonus(Tile tile) {
        Thing thing = things.get(tile);
        return thing == Thing.TARGET || thing == Thing.WORKSHOP ? thing : null;
    }

    /** Whether a tower could stand here once obstacles are cleared. */
    boolean isGround(Tile tile) {
        return tile.x() >= 0 && tile.y() >= 0 && tile.x() < WIDTH && tile.y() < HEIGHT
                && !isRoad(tile.x(), tile.y()) && things.get(tile) != Thing.CAMP;
    }
}
