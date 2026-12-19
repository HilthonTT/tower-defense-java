package com.hilthongames.towerdefense.client.graphics;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import com.hilthongames.towerdefense.rules.EnemyType;
import com.hilthongames.towerdefense.rules.TowerType;

import javafx.scene.Node;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;

/**
 * The pictures from Kenney's sheet, by number: 23 in a row, counted from 0 at
 * the top left.
 */
public final class Tiles {
    public static final int SIZE = 64;
    private static final int COLUMNS = 23;
    private static final int PIXELS = 128; // the sheet has double resolution
    private static final Image SHEET = new Image(
            Objects.requireNonNull(Tiles.class.getResourceAsStream("/assets/tiles.png"), "tiles.png is missing"));
    private static final Map<Integer, Image> CACHE = new HashMap<>();

    public static final int CRATER = 19;
    public static final int SPECKS = 20;
    public static final int STAR = 22;
    public static final int BULLET = 272;
    public static final int SHELL = 275;
    public static final int ROCKET = 251;
    public static final int BIG_ROCKET = 252;
    public static final int FLASH = 295;
    public static final int EXPLOSION = 296;
    public static final int FIRE = 298;
    public static final int FIRST_DIGIT = 276;
    public static final int PLUS = 289;

    private Tiles() {
    }

    public static Image get(int number) {
        return CACHE.computeIfAbsent(number, n -> new WritableImage(SHEET.getPixelReader(),
                n % COLUMNS * PIXELS, n / COLUMNS * PIXELS, PIXELS, PIXELS));
    }

    public static int base(int level) {
        return 179 + level;
    }

    /** @param loaded false while a rocket launcher has nothing on its rail */
    public static int turret(TowerType type, int level, boolean loaded) {
        return switch (type) {
            case GUNNER -> level < 3 ? 203 : 226;
            case CANNON -> 249;
            case TWIN -> 250;
            case ROCKET -> level < 3 ? loaded ? 206 : 229 : loaded ? 205 : 228;
        };
    }

    public static int body(EnemyType type) {
        return switch (type) {
            case SOLDIER -> 245;
            case SCOUT -> 247;
            case ROBOT -> 248;
            case TANK -> 268;
            case HEAVY_TANK, JUGGERNAUT -> 269;
            case PLANE -> 270;
            case BOMBER -> 271;
        };
    }

    /** The gun on top of a tank, or -1. */
    public static int gun(EnemyType type) {
        return switch (type) {
            case TANK -> 291;
            case HEAVY_TANK, JUGGERNAUT -> 292;
            default -> -1;
        };
    }

    public static int shadow(EnemyType type) {
        return type == EnemyType.BOMBER ? 294 : 293;
    }

    /** An enemy as a small picture, for the list of what comes next. */
    public static Node icon(EnemyType type, int size) {
        StackPane icon = new StackPane(view(body(type), size));
        if (gun(type) >= 0) {
            icon.getChildren().add(view(gun(type), size));
        }
        return icon;
    }

    /** A tower as a small picture for a button. */
    public static Node icon(TowerType type, int size) {
        StackPane icon = new StackPane(view(base(1), size), view(
                turret(type, 1, true), size));
        icon.setMinSize(size, size);
        icon.setMaxSize(size, size);
        return icon;
    }

    public static ImageView view(int number, int size) {
        ImageView view = new ImageView(get(number));
        view.setFitWidth(size);
        view.setFitHeight(size);
        return view;
    }
}
