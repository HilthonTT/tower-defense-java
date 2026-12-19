package com.hilthongames.towerdefense.client.battlefield;

import com.hilthongames.towerdefense.client.graphics.Track;
import com.hilthongames.towerdefense.rules.EnemyType;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.Path;
import com.hilthongames.towerdefense.rules.Waves;
import javafx.geometry.Point2D;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;

/** Between two waves, arrows show which ways the next one will take. */
final class RoutePainter {
    private RoutePainter() {
    }

    static void draw(GraphicsContext g, Game game, double seconds) {
        if (!game.canStartWave() || !game.enemies().isEmpty()) {
            return;
        }
        int next = game.wave() + 1;
        boolean aircraft = Waves.groups(game.map(), next).stream().anyMatch(group -> group.type().flying());
        g.setLineCap(StrokeLineCap.ROUND);
        g.setLineWidth(6);
        g.setStroke(Color.rgb(255, 255, 255, 0.55));
        game.map().ways(EnemyType.SOLDIER, next).forEach(path -> drawArrows(g, path, 1700, seconds));
        if (aircraft) {
            g.setLineWidth(4);
            g.setStroke(Color.rgb(231, 76, 60, 0.65));
            game.map().ways(EnemyType.PLANE, next).forEach(path -> drawArrows(g, path, 1100, seconds));
        }
    }

    private static void drawArrows(GraphicsContext g, Path path, int gap, double seconds) {
        for (int at = (int) (seconds * 900 % gap); at < path.length(); at += gap) {
            Point2D p = Track.point(path, at);
            g.save();
            g.translate(p.getX(), p.getY());
            g.rotate(Math.toDegrees(Track.heading(path, at)));
            g.strokePolyline(new double[] { -8, 6, -8 }, new double[] { -13, 0, 13 }, 3);
            g.restore();
        }
    }
}
