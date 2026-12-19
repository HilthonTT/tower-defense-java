package com.hilthongames.towerdefense.client.battlefield;

import com.hilthongames.towerdefense.client.graphics.Drawing;
import com.hilthongames.towerdefense.client.graphics.Tiles;
import com.hilthongames.towerdefense.client.graphics.Track;
import com.hilthongames.towerdefense.rules.Shot;
import com.hilthongames.towerdefense.rules.Tower;
import com.hilthongames.towerdefense.rules.TowerType;
import javafx.geometry.Point2D;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/** Draws the towers and what they fire. */
final class TowerPainter {
    private TowerPainter() {
    }

    /** @param angle where the turret points, in degrees */
    static void drawTower(GraphicsContext g, Tower tower, double angle, double seconds) {
        double x = Drawing.pixel(tower.tile().centre().x());
        double y = Drawing.pixel(tower.tile().centre().y());
        int sinceShot = tower.aim() == null ? Integer.MAX_VALUE : tower.stats().reload() - tower.reload();
        // A rocket launcher shows its next rocket halfway through loading.
        boolean loaded = sinceShot > tower.stats().reload() / 2;
        g.setFill(Color.rgb(20, 20, 10, 0.25));
        g.fillRoundRect(x - 22, y - 20, 54, 54, 14, 14);
        g.drawImage(Tiles.get(Tiles.base(tower.level())), x - 32, y - 32, Tiles.SIZE, Tiles.SIZE);
        g.save();
        g.translate(x, y);
        g.rotate(angle);
        double recoil = tower.type() != TowerType.ROCKET && sinceShot < 6 ? 3 - sinceShot / 2.0 : 0;
        g.setGlobalAlpha(tower.stunned() ? 0.55 : 1);
        g.drawImage(Tiles.get(Tiles.turret(tower.type(), tower.level(), loaded)), -32, -32 + recoil,
                Tiles.SIZE, Tiles.SIZE);
        g.setGlobalAlpha(1);
        if (tower.type() != TowerType.ROCKET && sinceShot < 4 && !tower.stunned()) {
            double size = tower.type() == TowerType.GUNNER ? 26 : 44;
            g.drawImage(Tiles.get(Tiles.FLASH), -size / 2, -30 - size / 2, size, size);
        }
        g.restore();
        if (tower.stunned()) {
            for (int i = 0; i < 3; i++) {
                double turn = seconds * 4 + i * 2.1;
                Drawing.turned(g, Tiles.STAR, x + Math.cos(turn) * 24, y + Math.sin(turn) * 12 - 18, 34, seconds * 90);
            }
        }
    }

    static void drawShot(GraphicsContext g, Shot shot) {
        Point2D at = Track.position(shot);
        Point2D to = Track.position(shot.aimedAt());
        double angle = Math.toDegrees(Math.atan2(to.getY() - Drawing.pixel(shot.from().y()),
                to.getX() - Drawing.pixel(shot.from().x()))) + 90;
        switch (shot.tower()) {
            case GUNNER -> Drawing.turned(g, Tiles.BULLET, at.getX(), at.getY(), 40, angle);
            case CANNON, TWIN -> Drawing.turned(g, Tiles.SHELL, at.getX(), at.getY(), Tiles.SIZE, angle);
            case ROCKET -> {
                boolean big = shot.level().splash() == TowerType.ROCKET.level(3).splash();
                Drawing.turned(g, big ? Tiles.BIG_ROCKET : Tiles.ROCKET, at.getX(), at.getY(), Tiles.SIZE, angle);
                double back = Math.toRadians(angle + 90);
                Drawing.turned(g, Tiles.FLASH, at.getX() + Math.cos(back) * 24, at.getY() + Math.sin(back) * 24, 30,
                        angle + 180);
            }
        }
    }
}
