package com.hilthongames.towerdefense.client.screens.game;

import com.hilthongames.towerdefense.client.graphics.Tiles;
import com.hilthongames.towerdefense.client.ui.Ui;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.TowerType;
import com.hilthongames.towerdefense.rules.Waves;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** The panel beside the battlefield: the numbers, and buttons for everything the player can do. */
final class ControlPanel extends VBox {
    /** What the buttons do. */
    interface Controls {
        void nextWave();

        void togglePause();

        void changeSpeed();

        void choose(TowerType type);

        /** Clears the obstacle when that is what is selected. */
        void upgrade();

        void sell();

        void giveUp();
    }

    private static final String GIVE_UP = "Give up";
    private static final double WIDTH = 276;

    private final Controls controls;
    private final Label lives = Ui.label("", "number");
    private final Label gold = Ui.label("", "number", "gold");
    private final Label wave = Ui.label("", "number");
    private final Label score = Ui.label("", "strong");
    private final ProgressBar health = Ui.bar("health");
    private final Label hint = Ui.message("inset");
    private final Map<TowerType, Button> towers = new EnumMap<>(TowerType.class);
    private final Button next;
    private final Button pause;
    private final Button speed;
    private final Button giveUp = Ui.wide(Ui.button(GIVE_UP, this::giveUp, "plain"));
    private final SelectionDetails details;

    ControlPanel(Set<TowerType> unlocked, Controls controls) {
        super(7);
        this.controls = controls;
        next = Ui.wide(Ui.button("", controls::nextWave, "primary"));
        pause = Ui.wide(Ui.button("", controls::togglePause));
        speed = Ui.wide(Ui.button("", controls::changeSpeed));
        details = new SelectionDetails(controls::upgrade, controls::sell);
        health.setPrefWidth(110);
        hint.setMinHeight(USE_PREF_SIZE);
        HBox.setHgrow(pause, Priority.ALWAYS);
        HBox.setHgrow(speed, Priority.ALWAYS);
        getChildren().addAll(new HBox(6, stat("Lives", lives), stat("Gold", gold), stat("Wave", wave)),
                Ui.row(8, health, score), next, new HBox(8, pause, speed), towerList(unlocked), details, hint,
                Ui.spacer(), giveUp);
        getStyleClass().add("panel");
        setPrefWidth(WIDTH);
        setMinWidth(WIDTH);
        showPaused(false);
        showSpeed(1);
    }

    private static VBox stat(String title, Label value) {
        VBox stat = Ui.column(0, Ui.label(title, "quiet"), value);
        stat.getStyleClass().add("inset");
        HBox.setHgrow(stat, Priority.ALWAYS);
        return stat;
    }

    private VBox towerList(Set<TowerType> unlocked) {
        VBox list = Ui.column(6);
        for (TowerType type : TowerType.values()) {
            if (!unlocked.contains(type)) {
                continue;
            }
            Button button = Ui.wide(Ui.button("", () -> controls.choose(type), "tower"));
            button.setGraphic(Ui.row(8, Tiles.icon(type, 38), Ui.column(0, Ui.label(type.title(), "strong"),
                    Ui.label(type.level(1).cost() + " gold", "gold")), Ui.spacer(), Ui.badge(towers.size() + 1)));
            button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            button.setMinHeight(54);
            button.setMaxHeight(54);
            towers.put(type, button);
            list.getChildren().add(button);
        }
        return list;
    }

    /**
     * Called every frame.
     *
     * @param placing  the tower in hand, or null
     * @param selected a tower or an obstacle, or null
     * @param over     also true when the player gave up, which the game does not know
     */
    void refresh(Game game, TowerType placing, GameMap.Tile selected, boolean over) {
        Ui.set(lives, Integer.toString(game.lives()));
        Ui.set(gold, Integer.toString(game.gold()));
        Ui.set(wave, game.wave() + "/" + Waves.COUNT);
        Ui.set(score, "Score " + Ui.number(game.score()));
        health.setProgress((double) game.lives() / Game.START_LIVES);
        Ui.set(next, game.wave() == Waves.COUNT ? "Last wave" : "Start wave " + (game.wave() + 1));
        next.setDisable(over || !game.canStartWave());
        for (Button button : List.of(pause, speed, giveUp)) {
            button.setDisable(over);
        }
        towers.forEach((type, button) -> {
            button.setDisable(over);
            button.setOpacity(game.gold() >= type.level(1).cost() ? 1 : 0.5);
            Ui.mark(button, "chosen", type == placing);
        });
        details.show(game, selected);
    }

    void hint(String text) {
        Ui.set(hint, text);
    }

    void showPaused(boolean paused) {
        pause.setText(paused ? "Go on" : "Pause");
    }

    void showSpeed(int times) {
        speed.setText("Speed " + times + "×");
    }

    /** Asks twice, because it cannot be undone. */
    private void giveUp() {
        if (giveUp.getText().equals(GIVE_UP)) {
            giveUp.setText("Click again to give up");
        } else {
            controls.giveUp();
        }
    }

    /** The player did something else after the first click. */
    void keepPlaying() {
        Ui.set(giveUp, GIVE_UP);
    }
}
