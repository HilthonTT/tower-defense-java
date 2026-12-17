package com.hilthongames.towerdefense.rules;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One game from the first tower to the last wave. It uses whole numbers and no
 * chance at all: the same actions
 * give the same result on every computer. That is how the backend checks a
 * score, by playing it again.
 *
 * <p>
 * A change to any rule or number changes results, so raise
 * {@link #RULES_VERSION} with it.
 */
public class Game {
    public static final int RULES_VERSION = 2;
    public static final int TICKS_PER_SECOND = 60;
    /** An hour of game time; a game that is still going then is lost. */
    public static final int MAX_TICKS = TICKS_PER_SECOND * 3600;
    public static final int START_LIVES = 20;

    private static final int CLEARED_GOLD = 30;
    private static final int CLEARED_GOLD_PER_WAVE = 6;
    private static final int EARLY_WAVE_GOLD = 15;
    private static final int EARLY_WAVE_SCORE = 100;
    private static final int SCORE_PER_GOLD = 10;
    private static final int SCORE_PER_WAVE = 100;
    private static final int SCORE_PER_LIFE = 250;
    private static final int STUN_TICKS = 150;
    private static final int STUN_RANGE = 3500;

    public enum State {
        PLAYING, WON, LOST
    }

    /** Why an action was refused; OK when it was not. */
    public enum Answer {
        OK, NOT_ENOUGH_GOLD, CANNOT_BUILD_HERE, TOWER_LOCKED, NO_TOWER_HERE, NOTHING_TO_CLEAR, HIGHEST_LEVEL,
        WAVE_STILL_ARRIVING,
        NO_MORE_WAVES, GAME_OVER
    }

    private record Arrival(int tick, EnemyType type, int wave, Path path) {
    }

    private final GameMap map;
    private final Set<TowerType> unlocked;
    private final Map<GameMap.Tile, Tower> towers = new LinkedHashMap<>();
    private final Map<GameMap.Tile, Thing> obstacles = new HashMap<>();
    private final List<Enemy> enemies = new ArrayList<>();
    private final List<Shot> shots = new ArrayList<>();
    private final Deque<Arrival> arrivals = new ArrayDeque<>();
    private final List<Happening> happenings = new ArrayList<>();
    private State state = State.PLAYING;
    private int tick;
    private int arrived;
    private int wave;
    private int wavesCleared;
    private int gold;
    private int lives = START_LIVES;
    private long score;

    public Game(GameMap map, Set<TowerType> unlocked) {
        this.map = map;
        this.unlocked = Set.copyOf(unlocked);
        gold = map.startGold();
        map.things().forEach((tile, thing) -> {
            if (thing.obstacle()) {
                obstacles.put(tile, thing);
            }
        });
    }

    /** Carries out an action now, whatever tick it carries. */
    public Answer perform(Action action) {
        if (state != State.PLAYING) {
            return Answer.GAME_OVER;
        }
        GameMap.Tile tile = new GameMap.Tile(action.x(), action.y());
        return switch (action.type()) {
            case BUILD -> build(tile, action.tower());
            case UPGRADE -> upgrade(towers.get(tile));
            case SELL -> sell(tile);
            case CLEAR -> clear(tile);
            case NEXT_WAVE -> nextWave();
        };
    }

    private Answer build(GameMap.Tile tile, TowerType type) {
        if (type == null || !unlocked.contains(type)) {
            return Answer.TOWER_LOCKED;
        }
        if (!canBuild(tile)) {
            return Answer.CANNOT_BUILD_HERE;
        }
        int cost = Tower.cost(type, 1, map.bonus(tile));
        if (gold < cost) {
            return Answer.NOT_ENOUGH_GOLD;
        }
        gold -= cost;
        towers.put(tile, new Tower(type, tile, map));
        return Answer.OK;
    }

    private Answer upgrade(Tower tower) {
        if (tower == null) {
            return Answer.NO_TOWER_HERE;
        }
        if (tower.level() == tower.type().maxLevel()) {
            return Answer.HIGHEST_LEVEL;
        }
        int cost = tower.nextStats().cost();
        if (gold < cost) {
            return Answer.NOT_ENOUGH_GOLD;
        }
        gold -= cost;
        tower.upgrade();
        return Answer.OK;
    }

    private Answer sell(GameMap.Tile tile) {
        Tower tower = towers.remove(tile);
        if (tower == null) {
            return Answer.NO_TOWER_HERE;
        }
        gold += tower.sellValue();
        return Answer.OK;
    }

    private Answer clear(GameMap.Tile tile) {
        Thing thing = obstacles.get(tile);
        if (thing == null) {
            return Answer.NOTHING_TO_CLEAR;
        }
        if (gold < thing.clearCost()) {
            return Answer.NOT_ENOUGH_GOLD;
        }
        gold -= thing.clearCost();
        obstacles.remove(tile);
        return Answer.OK;
    }

    private Answer nextWave() {
        if (wave == Waves.COUNT) {
            return Answer.NO_MORE_WAVES;
        }
        if (!arrivals.isEmpty()) {
            return Answer.WAVE_STILL_ARRIVING;
        }
        if (!enemies.isEmpty()) {
            gold += EARLY_WAVE_GOLD;
            score += EARLY_WAVE_SCORE;
        }
        wave++;
        int at = tick + 1;
        for (Waves.Group group : Waves.groups(map, wave)) {
            List<Path> ways = map.ways(group.type(), wave);
            for (int i = 0; i < group.count(); i++) {
                arrivals.add(new Arrival(at, group.type(), wave, ways.get(i % ways.size())));
                at += group.gap();
            }
        }
        return Answer.OK;
    }

    /** Moves the game one sixtieth of a second forward. */
    public void tick() {
        happenings.clear();
        if (state != State.PLAYING) {
            return;
        }
        tick++;
        while (!arrivals.isEmpty() && arrivals.peek().tick() <= tick) {
            Arrival arrival = arrivals.poll();
            enemies.add(new Enemy(arrived++, arrival.type(), Waves.health(arrival.type(), arrival.wave(), map),
                    arrival.path()));
        }
        moveEnemies();
        enemies.forEach(this::fireBack);
        towers.values().forEach(this::shoot);
        landShots();
        enemies.removeIf(enemy -> !enemy.alive());
        judge();
    }

    private void moveEnemies() {
        for (Iterator<Enemy> all = enemies.iterator(); all.hasNext();) {
            Enemy enemy = all.next();
            enemy.move(map.isPaved(enemy.position()));
            if (enemy.arrived()) {
                all.remove();
                lives = Math.max(0, lives - enemy.type().lives);
                happenings.add(new Happening.Escaped(enemy.type(), enemy.type().lives));
            }
        }
    }

    /** A juggernaut knocks out the closest tower in its reach that still works. */
    private void fireBack(Enemy enemy) {
        if (!enemy.gunReady()) {
            return;
        }
        Tower closest = null;
        long distance = (long) STUN_RANGE * STUN_RANGE;
        for (Tower tower : towers.values()) {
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

    private void shoot(Tower tower) {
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

    private static boolean canHit(TowerType tower, Enemy enemy) {
        return tower.hitsAir() || !enemy.type().flying();
    }

    private void landShots() {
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
                boolean struck = enemy == shot.target() || blast > 0 && canHit(shot.tower(), enemy)
                        && at.distanceSquared(enemy.position()) <= blast;
                if (struck && enemy.alive()) {
                    enemy.hit(shot.level().damage());
                    if (!enemy.alive()) {
                        gold += enemy.type().gold;
                        score += (long) enemy.type().gold * SCORE_PER_GOLD;
                        happenings.add(new Happening.Killed(enemy.type(), enemy.position(), enemy.type().gold));
                    }
                }
            }
        }
    }

    private void judge() {
        if (lives == 0 || tick >= MAX_TICKS) {
            state = State.LOST;
        } else if (enemies.isEmpty() && arrivals.isEmpty() && wavesCleared < wave) {
            for (int cleared = wavesCleared + 1; cleared <= wave; cleared++) {
                gold += CLEARED_GOLD + CLEARED_GOLD_PER_WAVE * cleared;
                score += SCORE_PER_WAVE;
            }
            wavesCleared = wave;
            if (wave == Waves.COUNT) {
                state = State.WON;
                score += (long) SCORE_PER_LIFE * lives + gold;
            }
        }
    }

    public GameMap map() {
        return map;
    }

    public Set<TowerType> unlocked() {
        return unlocked;
    }

    public State state() {
        return state;
    }

    public int currentTick() {
        return tick;
    }

    /** The last wave that was started; 0 before the first. */
    public int wave() {
        return wave;
    }

    public int wavesCleared() {
        return wavesCleared;
    }

    public boolean canStartWave() {
        return state == State.PLAYING && arrivals.isEmpty() && wave < Waves.COUNT;
    }

    public int gold() {
        return gold;
    }

    public int lives() {
        return lives;
    }

    public long score() {
        return score;
    }

    /** 0 for a lost game, otherwise 1 to 3 depending on the lives that are left. */
    public int stars() {
        return state != State.WON ? 0 : lives >= 18 ? 3 : lives >= 10 ? 2 : 1;
    }

    /** Whether there is room for a tower: no road, tower or obstacle. */
    public boolean canBuild(GameMap.Tile tile) {
        return map.isGround(tile) && !towers.containsKey(tile) && !obstacles.containsKey(tile);
    }

    /** The trees and rocks that are still there. */
    public Map<GameMap.Tile, Thing> obstacles() {
        return Collections.unmodifiableMap(obstacles);
    }

    public Tower towerAt(int x, int y) {
        return towers.get(new GameMap.Tile(x, y));
    }

    public Collection<Tower> towers() {
        return Collections.unmodifiableCollection(towers.values());
    }

    public List<Enemy> enemies() {
        return Collections.unmodifiableList(enemies);
    }

    public List<Shot> shots() {
        return Collections.unmodifiableList(shots);
    }

    public List<Happening> happenings() {
        return Collections.unmodifiableList(happenings);
    }
}
