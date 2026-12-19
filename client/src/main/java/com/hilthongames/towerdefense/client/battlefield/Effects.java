package com.hilthongames.towerdefense.client.battlefield;

import com.hilthongames.towerdefense.client.graphics.Drawing;
import com.hilthongames.towerdefense.client.graphics.Tiles;
import com.hilthongames.towerdefense.client.graphics.Track;
import com.hilthongames.towerdefense.rules.EnemyType;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.Happening;
import com.hilthongames.towerdefense.rules.Path;
import com.hilthongames.towerdefense.rules.Shot;
import com.hilthongames.towerdefense.rules.Tower;
import com.hilthongames.towerdefense.rules.TowerType;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javafx.geometry.Point2D;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/**
 * Explosions, smoke, craters, coins and the gold that floats up. Only for the
 * eye; the rules know nothing of it.
 */
final class Effects {
    private enum Layer {
        GROUND, AIR
    }

    private static final int MAX = 600;
    /** Instead of a picture: a soft round cloud, white or dark. */
    private static final int WHITE_SMOKE = -1;
    private static final int DARK_SMOKE = -2;
    private static final int[] COINS = { 272, 273, 274 };

    /**
     * @param grow how much larger it is at the end, as a part of its size
     * @param dx   how far it moves during its life
     * @param gold a number to show instead of a picture, or 0
     */
    private record Effect(Layer layer, int picture, double x, double y, double size, double grow, double dx, double dy,
            double turn, int born, int life, int gold) {
    }

    private final List<Effect> effects = new ArrayList<>();
    private final Random random = new Random();
    private int age;

    /** Call after every tick of the game. */
    void follow(Game game) {
        age++;

        effects.removeIf(effect -> age - effect.born() >= effect.life());
        if (effects.size() > MAX) {
            return;
        }

        for (Happening happening : game.happenings()) {
            switch (happening) {
                case Happening.Hit(TowerType tower, Path.Point at) -> hit(tower, Drawing.pixel(at.x()),
                        Drawing.pixel(at.y()));
                case Happening.Killed killed -> killed(killed.type(), Drawing.pixel(killed.at().x()),
                        Drawing.pixel(killed.at().y()), killed.gold());
                case Happening.Stunned(Tower tower, Path.Point from) -> {
                    air(Tiles.EXPLOSION, Drawing.pixel(tower.tile().centre().x()),
                            Drawing.pixel(tower.tile().centre().y()), 70, 0.8, 24);
                    air(Tiles.FLASH, Drawing.pixel(from.x()), Drawing.pixel(from.y()), 60, 0.4, 10);
                }
                case Happening.Fired fired -> {
                    // The flash is drawn with the tower, because it turns with the barrel.
                }
                case Happening.Escaped escaped -> {
                    // Shown by the number of lives.
                }
            }
        }

        if (age % 3 == 0) {
            for (Shot shot : game.shots()) {
                if (shot.tower() == TowerType.ROCKET) {
                    Point2D at = Track.position(shot);
                    smoke(WHITE_SMOKE, at.getX(), at.getY(), 11, 34);
                }
            }
        }
        if (age % 12 == 0) {
            for (Tower tower : game.towers()) {
                if (tower.stunned()) {
                    smoke(DARK_SMOKE, Drawing.pixel(tower.tile().centre().x()),
                            Drawing.pixel(tower.tile().centre().y()), 20, 50);
                }
            }
        }
    }

    private void hit(TowerType tower, double x, double y) {
        switch (tower) {
            case GUNNER -> air(Tiles.BULLET, x, y, 34, -0.6, 6);
            case CANNON -> air(Tiles.EXPLOSION, x, y, 52, 0.8, 14);
            case TWIN -> air(Tiles.EXPLOSION, x, y, 40, 0.5, 10);
            case ROCKET -> {
                air(Tiles.EXPLOSION, x, y, 84, 0.9, 20);
                for (int i = 0; i < 4; i++) {
                    smoke(WHITE_SMOKE, x + random.nextInt(40) - 20, y + random.nextInt(40) - 20, 20, 40);
                }
                mark(x, y, 48, 300);
            }
        }
    }

    private void killed(EnemyType type, double x, double y, int gold) {
        boolean boss = type == EnemyType.JUGGERNAUT;
        boolean machine = gold >= 10;
        if (machine) {
            air(Tiles.FIRE, x, y, boss ? 150 : 64, 1.2, boss ? 45 : 26);
            for (int i = 0; i < (boss ? 14 : 4); i++) {
                smoke(DARK_SMOKE, x + random.nextInt(50) - 25, y + random.nextInt(50) - 25, boss ? 34 : 20, 60);
            }
            if (!type.flying()) {
                mark(x, y, boss ? 110 : 64, 900);
            }
        } else {
            smoke(WHITE_SMOKE, x, y, 16, 22);
        }
        for (int i = 0; i < Math.min(8, 1 + gold / 8); i++) {
            double angle = random.nextDouble() * 2 * Math.PI;
            double far = 12 + random.nextInt(24);
            effects.add(new Effect(Layer.GROUND, COINS[random.nextInt(COINS.length)], x, y, 60, 0,
                    Math.cos(angle) * far, Math.sin(angle) * far, 0, age, 70 + random.nextInt(40), 0));
        }
        effects.add(new Effect(Layer.AIR, 0, x, y - 14, boss ? 26 : 18, 0, 0, -30, 0, age, 50, gold));
    }

    /** Leaves and dust where a tree or rock was cleared. */
    void cleared(GameMap.Tile tile) {
        double x = Drawing.pixel(tile.centre().x());
        double y = Drawing.pixel(tile.centre().y());
        for (int i = 0; i < 9; i++) {
            smoke(WHITE_SMOKE, x + random.nextInt(50) - 25, y + random.nextInt(50) - 25, 22, 34);
        }
    }

    private void air(int picture, double x, double y, double size, double grow, int life) {
        effects.add(new Effect(Layer.AIR, picture, x, y, size, grow, 0, 0, random.nextInt(50) - 25, age, life, 0));
    }

    private void mark(double x, double y, double size, int life) {
        effects.add(new Effect(Layer.GROUND, Tiles.CRATER, x, y, size, 0, 0, 0, random.nextInt(360), age, life, 0));
    }

    private void smoke(int kind, double x, double y, double size, int life) {
        effects.add(new Effect(Layer.AIR, kind, x, y, size, 1.4, random.nextInt(14) - 7, -10, 0, age, life, 0));
    }

    void drawGround(GraphicsContext g) {
        draw(g, Layer.GROUND);
    }

    void drawAir(GraphicsContext g) {
        draw(g, Layer.AIR);
    }

    private void draw(GraphicsContext g, Layer layer) {
        for (Effect effect : effects) {
            if (effect.layer() != layer) {
                continue;
            }
            double part = (double) (age - effect.born()) / effect.life();
            double alpha = Math.min(1, 2 * (1 - part));
            double size = effect.size() * (1 + effect.grow() * part);
            // Fast at first and then slower, like something that is thrown.
            double moved = 1 - (1 - part) * (1 - part) * (1 - part);
            double x = effect.x() + effect.dx() * moved;
            double y = effect.y() + effect.dy() * moved;
            if (effect.gold() > 0) {
                g.setGlobalAlpha(alpha);
                drawNumber(g, effect.gold(), x, y, size);
            } else if (effect.picture() < 0) {
                g.setGlobalAlpha(0.45 * (1 - part));
                g.setFill(effect.picture() == WHITE_SMOKE ? Color.WHITE : Color.web("#3c3a38"));
                g.fillOval(x - size / 2, y - size / 2, size, size);
            } else {
                g.setGlobalAlpha(alpha);
                Drawing.turned(g, effect.picture(), x, y, size, effect.turn());
            }
        }
        g.setGlobalAlpha(1);
    }

    /** "+12" in Kenney's digits. */
    private static void drawNumber(GraphicsContext g, int number, double x, double y, double step) {
        String digits = Integer.toString(number);
        double size = step * 2;
        double left = x - digits.length() * step / 2 - step / 2;
        g.drawImage(Tiles.get(Tiles.PLUS), left - size / 2, y - size / 2, size, size);
        for (int i = 0; i < digits.length(); i++) {
            g.drawImage(Tiles.get(Tiles.FIRST_DIGIT + digits.charAt(i) - '0'),
                    left + (i + 1) * step * 0.9 - size / 2, y - size / 2, size, size);
        }
    }
}
