package com.hilthongames.towerdefense.client.battlefield;

import com.hilthongames.towerdefense.client.graphics.Drawing;
import com.hilthongames.towerdefense.client.graphics.Tiles;
import com.hilthongames.towerdefense.client.graphics.Track;
import com.hilthongames.towerdefense.rules.Enemy;
import com.hilthongames.towerdefense.rules.EnemyType;
import javafx.geometry.Point2D;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/** Draws the enemies, their shadows and how much health they have left. */
final class EnemyPainter {
    private static final Color STRONG = Color.web("#2ecc71");
    private static final Color HURT = Color.web("#f5c518");
    private static final Color WEAK = Color.web("#e74c3c");
    private static final Color FRAME = Color.rgb(43, 28, 15, 0.82);

    private EnemyPainter() {
    }

    private static double size(EnemyType type) {
        return type == EnemyType.JUGGERNAUT ? 108 : type == EnemyType.BOMBER ? 80 : Tiles.SIZE;
    }

    static void drawShadow(GraphicsContext g, Enemy enemy) {
        Point2D at = Track.position(enemy);
        Drawing.turned(g, Tiles.shadow(enemy.type()), at.getX() - 22, at.getY() + 34, size(enemy.type()),
                Math.toDegrees(Track.heading(enemy)));
    }

    /** @param seconds the time on the clock, for everything that moves by itself */
    static void drawEnemy(GraphicsContext g, Enemy enemy, double seconds) {
        Point2D at = Track.position(enemy);
        double angle = Math.toDegrees(Track.heading(enemy));
        double size = size(enemy.type());
        if (!enemy.type().flying()) {
            boolean machine = Tiles.gun(enemy.type()) >= 0;
            double shadow = machine ? size * 0.72 : 24;
            g.setFill(Color.rgb(20, 15, 5, 0.22));
            g.fillOval(at.getX() - shadow / 2 + 3, at.getY() - shadow / 2 + 5, shadow, shadow);
        }
        // Soldiers sway a little as they walk.
        double sway = enemy.type().flying() || Tiles.gun(enemy.type()) >= 0 ? 0
                : Math.sin(seconds * 11 + enemy.number()) * 7;
        Drawing.turned(g, Tiles.body(enemy.type()), at.getX(), at.getY(), size, angle + sway);
        if (Tiles.gun(enemy.type()) >= 0) {
            Drawing.turned(g, Tiles.gun(enemy.type()), at.getX(), at.getY(), size, angle);
        }
        if (enemy.type() == EnemyType.JUGGERNAUT) {
            g.setStroke(WEAK);
            g.setLineWidth(3);
            double pulse = 50 + Math.sin(seconds * 5) * 4;
            g.strokeOval(at.getX() - pulse, at.getY() - pulse, 2 * pulse, 2 * pulse);
        }
    }

    static void drawHealth(GraphicsContext g, Enemy enemy) {
        if (enemy.health() >= enemy.maxHealth() || !enemy.alive()) {
            return;
        }
        Point2D at = Track.position(enemy);
        double width = enemy.type() == EnemyType.JUGGERNAUT ? 80 : 32;
        double x = at.getX() - width / 2;
        double y = at.getY() - size(enemy.type()) / 2 - 2;
        double part = (double) enemy.health() / enemy.maxHealth();
        g.setFill(FRAME);
        g.fillRoundRect(x - 1, y - 1, width + 2, 7, 4, 4);
        g.setFill(part > 0.5 ? STRONG : part > 0.25 ? HURT : WEAK);
        g.fillRoundRect(x, y, width * part, 5, 3, 3);
    }
}
