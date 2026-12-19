package com.hilthongames.towerdefense.client.battlefield;

import com.hilthongames.towerdefense.client.graphics.Drawing;
import com.hilthongames.towerdefense.client.graphics.Track;
import com.hilthongames.towerdefense.rules.Enemy;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.Happening;
import com.hilthongames.towerdefense.rules.Path;
import com.hilthongames.towerdefense.rules.Tower;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import javafx.geometry.Point2D;

/** Where the turrets point; they turn towards their target instead of jumping to it. */
final class Turrets {
    private static final double TURN_PER_TICK = 0.35;

    /** In degrees. */
    private static final class Turret {
        private double angle;
        private double goal;
    }

    private final Map<Tower, Turret> turrets = new IdentityHashMap<>();

    /** Call after every tick of the game. */
    void follow(Game game) {
        for (Happening happening : game.happenings()) {
            if (happening instanceof Happening.Fired(Tower tower, Enemy target)) {
                Point2D at = Track.position(target);
                Path.Point from = tower.tile().centre();
                turrets.computeIfAbsent(tower, t -> new Turret()).goal = Math.toDegrees(Math.atan2(
                        at.getY() - Drawing.pixel(from.y()), at.getX() - Drawing.pixel(from.x()))) + 90;
            }
        }
        for (Turret turret : turrets.values()) {
            turret.angle += Math.IEEEremainder(turret.goal - turret.angle, 360) * TURN_PER_TICK;
        }
        turrets.keySet().retainAll(new ArrayList<>(game.towers())); // forget the ones that were sold
    }

    double angle(Tower tower) {
        Turret turret = turrets.get(tower);
        return turret == null ? 0 : turret.angle;
    }
}
