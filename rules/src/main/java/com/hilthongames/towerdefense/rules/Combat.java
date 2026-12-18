package com.hilthongames.towerdefense.rules;

import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;

/** Towers shooting at enemies, and juggernauts shooting back. */
final class Combat {
    private static final int STUN_TICKS = 150;
    private static final int STUN_RANGE = 3500;

    private final Collection<Tower> towers;
    private final List<Enemy> enemies;
    private final List<Shot> shots;
    private final List<Happening> happenings;

    Combat(Collection<Tower> towers, List<Enemy> enemies, List<Shot> shots, List<Happening> happenings) {
        this.towers = towers;
        this.enemies = enemies;
        this.shots = shots;
        this.happenings = happenings;
    }

    /** A juggernaut knocks out the closest tower in its reach that still works. */
    void fireBack(Enemy enemy) {
        if (!enemy.gunReady()) {
            return;
        }
        Tower closest = null;
        long distance = (long) STUN_RANGE * STUN_RANGE;
        for (Tower tower : towers) {
            long d = tower.tile().centre().distanceSquared(enemy.position());
            if (d <= distance && !tower.stunned()) {
                closest = tower;
                distance = d;
            }
        }
        if (closest != null) {
            closest.stun(STUN_TICKS);
            enemy.gunFired();
            happenings.add(new Happening.Stunned(closest, enemy.position()));
        }
    }

    /** Fires at the enemy in reach that is closest to the end, when the tower is ready. */
    void shoot(Tower tower) {
        if (!tower.ready()) {
            return;
        }
        Path.Point centre = tower.tile().centre();
        long reach = (long) tower.stats().range() * tower.stats().range();
        Enemy best = null;
        for (Enemy enemy : enemies) {
            if ((best == null || enemy.remaining() < best.remaining()) && canHit(tower.type(), enemy)
                    && centre.distanceSquared(enemy.position()) <= reach) {
                best = enemy;
            }
        }
        if (best != null) {
            tower.fireAt(best);
            shots.add(new Shot(tower, best));
            happenings.add(new Happening.Fired(tower, best));
        }
    }

    /** Hits with the shots that arrive in this tick; tells about every enemy that dies of it. */
    void landShots(Consumer<Enemy> killed) {
        for (Iterator<Shot> all = shots.iterator(); all.hasNext();) {
            Shot shot = all.next();
            if (!shot.landed()) {
                continue;
            }
            all.remove();
            Path.Point at = shot.to();
            happenings.add(new Happening.Hit(shot.tower(), at));
            long blast = (long) shot.level().splash() * shot.level().splash();
            for (Enemy enemy : enemies) {
                boolean struck = enemy == shot.aimedAt() || blast > 0 && canHit(shot.tower(), enemy)
                        && at.distanceSquared(enemy.position()) <= blast;
                if (struck && enemy.alive()) {
                    enemy.hit(shot.level().damage());
                    if (!enemy.alive()) {
                        killed.accept(enemy);
                    }
                }
            }
        }
    }

    private static boolean canHit(TowerType tower, Enemy enemy) {
        return tower.hitsAir() || !enemy.type().flying();
    }
}
