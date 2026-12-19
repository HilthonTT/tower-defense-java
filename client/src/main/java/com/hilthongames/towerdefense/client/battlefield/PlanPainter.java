package com.hilthongames.towerdefense.client.battlefield;

import com.hilthongames.towerdefense.client.graphics.Drawing;
import com.hilthongames.towerdefense.client.graphics.Tiles;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.Land;
import com.hilthongames.towerdefense.rules.Thing;
import com.hilthongames.towerdefense.rules.Tower;
import com.hilthongames.towerdefense.rules.TowerType;
import javafx.geometry.VPos;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;

/** Draws what the player is about to do: the selected tile, the free tiles and the tower in hand. */
final class PlanPainter {
    private static final Color POSSIBLE = Color.web("#2ecc71");
    private static final Color IMPOSSIBLE = Color.web("#e74c3c");
    private static final Color CAPTION_BACKGROUND = Color.rgb(43, 28, 15, 0.82);
    private static final Font CAPTION = Font.font("Segoe UI", FontWeight.BOLD, 17);

    private final Game game;
    /** The tile under the mouse; null when it is outside. */
    private GameMap.Tile pointer;
    /** The tower in hand, or null. */
    private TowerType placing;
    /** A tower or an obstacle, or null. */
    private GameMap.Tile selected;

    PlanPainter(Game game) {
        this.game = game;
    }

    void show(GameMap.Tile newPointer, TowerType newPlacing, GameMap.Tile newSelected) {
        pointer = newPointer;
        placing = newPlacing;
        selected = newSelected;
    }

    void draw(GraphicsContext g) {
        drawSelected(g);
        if (placing != null) {
            drawFreeTiles(g);
        }
        if (pointer != null) {
            drawPointer(g);
        }
    }

    private void drawSelected(GraphicsContext g) {
        if (selected == null) {
            return;
        }
        Tower tower = game.towerAt(selected.x(), selected.y());
        if (tower != null) {
            drawRange(g, selected, tower.stats().range(), Color.WHITE);
        } else {
            g.setStroke(Color.WHITE);
            g.setLineWidth(3);
            g.strokeRoundRect(selected.x() * Tiles.SIZE + 2, selected.y() * Tiles.SIZE + 2, Tiles.SIZE - 4,
                    Tiles.SIZE - 4, 10, 10);
        }
    }

    private void drawFreeTiles(GraphicsContext g) {
        g.setStroke(Color.rgb(67, 41, 15, 0.4));
        g.setLineWidth(2);
        for (int x = 0; x < GameMap.WIDTH; x++) {
            for (int y = 0; y < GameMap.HEIGHT; y++) {
                if (game.canBuild(new GameMap.Tile(x, y))) {
                    g.strokeRoundRect(x * Tiles.SIZE + 7, y * Tiles.SIZE + 7, Tiles.SIZE - 14, Tiles.SIZE - 14, 8, 8);
                }
            }
        }
    }

    private void drawPointer(GraphicsContext g) {
        Land land = game.map().land(pointer.x(), pointer.y());
        Thing bonus = game.map().bonus(pointer);
        if (placing != null) {
            TowerType.Level strength = Tower.strength(placing, 1, land, bonus);
            boolean possible = game.canBuild(pointer) && game.gold() >= strength.cost();
            drawRange(g, pointer, strength.range(), possible ? POSSIBLE : IMPOSSIBLE);
            g.setGlobalAlpha(possible ? 0.85 : 0.4);
            double x = pointer.x() * Tiles.SIZE;
            double y = pointer.y() * Tiles.SIZE;
            g.drawImage(Tiles.get(Tiles.base(1)), x, y, Tiles.SIZE, Tiles.SIZE);
            g.drawImage(Tiles.get(Tiles.turret(placing, 1, true)), x, y, Tiles.SIZE, Tiles.SIZE);
            g.setGlobalAlpha(1);
        }
        String advantage = Advantage.of(land, bonus);
        if (!advantage.isEmpty() && game.canBuild(pointer)) {
            drawCaption(g, advantage, (pointer.x() + 0.5) * Tiles.SIZE, pointer.y() * Tiles.SIZE - 18);
        }
    }

    private static void drawCaption(GraphicsContext g, String text, double x, double y) {
        Text measure = new Text(text);
        measure.setFont(CAPTION);
        double width = measure.getLayoutBounds().getWidth() + 20;
        double left = Math.clamp(x - width / 2, 4, Drawing.WIDTH - width - 4);
        double top = Math.max(4, y - 14);
        g.setFill(CAPTION_BACKGROUND);
        g.fillRoundRect(left, top, width, 28, 10, 10);
        g.setFill(Color.web("#fff6e2"));
        g.setFont(CAPTION);
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.CENTER);
        g.fillText(text, left + width / 2, top + 14);
    }

    private static void drawRange(GraphicsContext g, GameMap.Tile tile, int range, Color color) {
        double x = Drawing.pixel(tile.centre().x());
        double y = Drawing.pixel(tile.centre().y());
        double radius = Drawing.pixel(range);
        g.setFill(color.deriveColor(0, 1, 1, 0.15));
        g.fillOval(x - radius, y - radius, 2 * radius, 2 * radius);
        g.setStroke(color.deriveColor(0, 1, 1, 0.8));
        g.setLineWidth(2);
        g.strokeOval(x - radius, y - radius, 2 * radius, 2 * radius);
    }
}
