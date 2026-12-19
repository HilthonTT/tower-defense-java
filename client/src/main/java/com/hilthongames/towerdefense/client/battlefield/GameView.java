package com.hilthongames.towerdefense.client.battlefield;

import com.hilthongames.towerdefense.client.graphics.Drawing;
import com.hilthongames.towerdefense.client.graphics.Tiles;
import com.hilthongames.towerdefense.client.landscape.Ground;
import com.hilthongames.towerdefense.client.landscape.Obstacles;
import com.hilthongames.towerdefense.rules.Enemy;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.TowerType;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.transform.Scale;

/** The battlefield: puts all its layers on top of each other and makes them fit the window. */
public final class GameView extends Pane {
    /** Canvas pixels per point, so it stays sharp when the window is large. */
    private static final double DETAIL = 1.5;
    private static final int CLOUDS = 4;

    private final Canvas ground = new Canvas(Drawing.WIDTH * DETAIL, Drawing.HEIGHT * DETAIL);
    private final Canvas action = new Canvas(Drawing.WIDTH * DETAIL, Drawing.HEIGHT * DETAIL);
    private final Game game;
    private final Effects effects = new Effects();
    private final Turrets turrets = new Turrets();
    private final PlanPainter plan;
    /** Goes on while the game is paused, for the clouds and arrows. */
    private double seconds;

    public GameView(Game game) {
        this.game = game;
        plan = new PlanPainter(game);
        getStyleClass().add("battlefield");
        getChildren().addAll(ground, action);
        ground.getGraphicsContext2D().scale(DETAIL, DETAIL);
        action.getGraphicsContext2D().scale(DETAIL, DETAIL);
        Ground.draw(ground.getGraphicsContext2D(), game.map());
        setMinSize(0, 0);
        setPrefSize(Drawing.WIDTH, Drawing.HEIGHT);
    }

    /** What the mouse points at; its events carry the places that {@link #tileAt} understands. */
    public Canvas surface() {
        return action;
    }

    /** The tile under a mouse position on the surface, or null outside the map. */
    public GameMap.Tile tileAt(double x, double y) {
        int column = (int) Math.floor(x / DETAIL / Tiles.SIZE);
        int row = (int) Math.floor(y / DETAIL / Tiles.SIZE);
        return column < 0 || row < 0 || column >= GameMap.WIDTH || row >= GameMap.HEIGHT ? null
                : new GameMap.Tile(column, row);
    }

    /**
     * Shows what the player is doing.
     *
     * @param pointer  the tile under the mouse, or null
     * @param placing  the tower in hand, or null
     * @param selected a tower or an obstacle, or null
     */
    public void show(GameMap.Tile pointer, TowerType placing, GameMap.Tile selected) {
        plan.show(pointer, placing, selected);
    }

    /** Call when the player cleared a tree or a rock. */
    public void cleared(GameMap.Tile tile) {
        effects.cleared(tile);
    }

    /** Call after every tick of the game. */
    public void ticked() {
        effects.follow(game);
        turrets.follow(game);
    }

    @Override
    protected void layoutChildren() {
        double scale = Math.min(getWidth() / Drawing.WIDTH, getHeight() / Drawing.HEIGHT) / DETAIL;
        for (Canvas canvas : new Canvas[] { ground, action }) {
            canvas.getTransforms().setAll(new Scale(scale, scale));
            canvas.relocate((getWidth() - Drawing.WIDTH * DETAIL * scale) / 2, (getHeight() - Drawing.HEIGHT * DETAIL * scale) / 2);
        }
    }

    public void draw(double secondsPassed) {
        seconds += secondsPassed;
        GraphicsContext g = action.getGraphicsContext2D();
        g.clearRect(0, 0, Drawing.WIDTH, Drawing.HEIGHT);
        effects.drawGround(g);
        RoutePainter.draw(g, game, seconds);
        List<Enemy> flying = new ArrayList<>();
        for (Enemy enemy : game.enemies()) {
            if (enemy.type().flying()) {
                flying.add(enemy);
                EnemyPainter.drawShadow(g, enemy);
            } else {
                EnemyPainter.drawEnemy(g, enemy, seconds);
            }
        }
        game.obstacles().forEach((tile, thing) -> Obstacles.draw(g, game.map(), tile, thing));
        game.towers().forEach(tower -> TowerPainter.drawTower(g, tower, turrets.angle(tower), seconds));
        game.shots().forEach(shot -> TowerPainter.drawShot(g, shot));
        flying.forEach(enemy -> EnemyPainter.drawEnemy(g, enemy, seconds));
        effects.drawAir(g);
        drawClouds(g);
        game.enemies().forEach(enemy -> EnemyPainter.drawHealth(g, enemy));
        plan.draw(g);
    }

    /** Shadows of clouds that drift over the land. */
    private void drawClouds(GraphicsContext g) {
        for (int i = 0; i < CLOUDS; i++) {
            double radius = 190 + i * 45;
            double span = Drawing.WIDTH + 2 * radius;
            double x = (seconds * (9 + i * 3) + i * 470) % span - radius;
            double y = (i * 310 + 90) % Drawing.HEIGHT;
            g.setFill(new RadialGradient(0, 0, x, y, radius, false, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.rgb(15, 30, 30, 0.13)), new Stop(0.55, Color.rgb(15, 30, 30, 0.1)),
                    new Stop(1, Color.TRANSPARENT)));
            g.fillOval(x - radius, y - radius, 2 * radius, 2 * radius);
        }
    }
}
