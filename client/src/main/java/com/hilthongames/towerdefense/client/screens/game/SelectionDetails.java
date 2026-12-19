package com.hilthongames.towerdefense.client.screens.game;

import com.hilthongames.towerdefense.client.battlefield.Advantage;
import com.hilthongames.towerdefense.client.ui.Ui;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.Thing;
import com.hilthongames.towerdefense.rules.Tower;
import com.hilthongames.towerdefense.rules.TowerType;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** What the player can do with the tower or obstacle they clicked on. */
final class SelectionDetails extends VBox {
    private final Label title = Ui.label("", "strong");
    private final Label text = Ui.label("", "quiet");
    private final Button upgrade;
    private final Button sell;

    /** @param upgrade also clears an obstacle */
    SelectionDetails(Runnable upgrade, Runnable sell) {
        super(5);
        this.upgrade = Ui.wide(Ui.button("", upgrade, "primary"));
        this.sell = Ui.wide(Ui.button("", sell));
        text.setMinHeight(USE_PREF_SIZE);
        setMinHeight(USE_PREF_SIZE);
        getChildren().addAll(title, text, this.upgrade, this.sell);
        getStyleClass().add("details");
    }

    /** @param selected a tower or an obstacle; null hides everything */
    void show(Game game, GameMap.Tile selected) {
        Ui.show(this, selected != null);
        if (selected == null) {
            return;
        }
        Tower tower = game.towerAt(selected.x(), selected.y());
        Ui.show(sell, tower != null);
        if (tower != null) {
            showTower(tower, game.gold());
        } else {
            showObstacle(game.obstacles().get(selected), game.gold());
        }
    }

    private void showObstacle(Thing thing, int gold) {
        Ui.set(title, thing.title());
        Ui.set(text, "Clear it to make room for a tower.");
        Ui.set(upgrade, "Clear for " + thing.clearCost() + " gold");
        upgrade.setDisable(gold < thing.clearCost());
    }

    private void showTower(Tower tower, int gold) {
        TowerType.Level now = tower.stats();
        boolean highest = tower.level() == tower.type().maxLevel();
        TowerType.Level then = tower.nextStats();
        String advantage = Advantage.of(tower.land(), tower.bonus());
        Ui.set(title, tower.type().title() + "  ·  level " + tower.level());
        Ui.set(text, "Damage " + change(now.damage(), then.damage())
                + "\nShots per second " + change(perSecond(now), perSecond(then))
                + "\nRange " + change(now.range() / 1000.0, then.range() / 1000.0)
                + (advantage.isEmpty() ? "" : "\n" + advantage));
        Ui.set(upgrade, highest ? "Highest level" : "Upgrade for " + then.cost() + " gold");
        upgrade.setDisable(highest || gold < then.cost());
        Ui.set(sell, "Sell for " + tower.sellValue() + " gold");
    }

    private static double perSecond(TowerType.Level level) {
        return Math.round(10.0 * Game.TICKS_PER_SECOND / level.reload()) / 10.0;
    }

    private static String change(Number now, Number then) {
        return now.equals(then) ? now.toString() : now + " → " + then;
    }
}
