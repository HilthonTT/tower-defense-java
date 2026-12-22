package com.hilthongames.towerdefense.client.screens.game;

import com.hilthongames.towerdefense.client.battlefield.GameView;
import com.hilthongames.towerdefense.client.net.Server;
import com.hilthongames.towerdefense.client.screens.Navigator;
import com.hilthongames.towerdefense.client.ui.Ui;
import com.hilthongames.towerdefense.rules.Action;
import com.hilthongames.towerdefense.rules.EnemyType;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.Replay;
import com.hilthongames.towerdefense.rules.Tower;
import com.hilthongames.towerdefense.rules.TowerType;
import com.hilthongames.towerdefense.rules.Waves;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/**
 * Plays one game: it turns clicks into actions, runs the rules sixty times a second, and records every action so the
 * backend can check the result.
 */
public final class GameScreen extends BorderPane implements ControlPanel.Controls {
    private static final int MAX_SPEED = 3;
    private static final long TICK_NANOS = 1_000_000_000L / Game.TICKS_PER_SECOND;
    private static final long LONGEST_FRAME_NANOS = 100_000_000L;

    private final Navigator app;
    private final Server server;
    private final String run;
    private final Game game;
    private final List<Action> actions = new ArrayList<>();

    private final GameView view;
    private final ControlPanel panel;
    private final StackPane stage = new StackPane();
    private final NextWave coming = new NextWave();
    private final Label news = Ui.message("news", "inset");
    private final PauseTransition newsTime = new PauseTransition(Duration.seconds(5));

    private final AnimationTimer timer = new AnimationTimer() {
        @Override
        public void handle(long now) {
            frame(now);
        }
    };
    /** 0 before the first frame. */
    private long lastFrame;
    private long owed;
    private int speed = 1;
    private boolean paused;
    private boolean over;
    private TowerType placing;
    /** The keys that are down now. */
    private final Set<KeyCode> held = EnumSet.noneOf(KeyCode.class);
    /** A tower or an obstacle. */
    private GameMap.Tile selected;
    private GameMap.Tile pointer;

    /**
     * @param server null without an account
     * @param run    the backend's id for this game, or null when it does not count
     */
    public GameScreen(Navigator app, Server server, GameMap map, Set<TowerType> towers, String run) {
        this.app = app;
        this.server = server;
        this.run = run;
        game = new Game(map, towers);
        view = new GameView(game);
        panel = new ControlPanel(game.unlocked(), this);
        stage.getChildren().addAll(view, coming, news);
        stage.setMinSize(0, 0);
        news.setMouseTransparent(true);
        StackPane.setAlignment(coming, Pos.TOP_LEFT);
        StackPane.setAlignment(news, Pos.TOP_CENTER);
        StackPane.setMargin(coming, new Insets(8));
        StackPane.setMargin(news, new Insets(70, 8, 8, 8));
        newsTime.setOnFinished(event -> news.setText(""));
        setCenter(stage);
        setRight(panel);

        view.surface().setOnMouseMoved(this::point);
        view.surface().setOnMouseDragged(this::point);
        view.surface().setOnMouseExited(event -> pointer = null);
        view.surface().setOnMousePressed(this::click);
        // A filter, so Space works even when a button was the last thing clicked.
        addEventFilter(KeyEvent.KEY_PRESSED, this::key);
        addEventFilter(KeyEvent.KEY_RELEASED, event -> held.remove(event.getCode()));
        tell(map.description());
        coming.show(game);
        refresh();
    }

    public void begin() {
        timer.start();
    }

    public void end() {
        timer.stop();
    }

    // ---- Time ----

    private void frame(long now) {
        // After a hiccup the game goes on from where it was instead of racing to catch up.
        long passed = lastFrame == 0 ? 0 : Math.min(now - lastFrame, LONGEST_FRAME_NANOS);
        lastFrame = now;
        if (!paused && !over) {
            play(passed);
        }
        view.show(pointer, placing, selected);
        view.draw(passed / 1e9);
    }

    private void play(long nanos) {
        owed += nanos * speed;
        while (owed >= TICK_NANOS && game.state() == Game.State.PLAYING) {
            owed -= TICK_NANOS;
            game.tick();
            view.ticked();
        }
        if (game.state() != Game.State.PLAYING) {
            finish();
        }
        refresh();
    }

    private void finish() {
        over = true;
        letGo();
        stage.getChildren().add(new ResultCard(game, server, run, actions, app::showMenu));
        refresh();
    }

    // ---- What the player does ----

    /** @return whether the rules allowed it */
    private boolean perform(Action action) {
        if (over) {
            return false;
        }
        if (actions.size() >= Replay.MAX_ACTIONS) {
            explain("You cannot do more in one game.");
            return false;
        }
        panel.keepPlaying();
        Game.Answer answer = game.perform(action);
        if (answer == Game.Answer.OK) {
            actions.add(action);
            panel.hint("");
        } else {
            explain(explanation(answer));
        }
        if (selectedTower() == null && !game.obstacles().containsKey(selected)) {
            selected = null; // It was just sold or cleared.
        }
        refresh();
        return answer == Game.Answer.OK;
    }

    /** Beside a selection the panel has no room left for a hint. */
    private void explain(String text) {
        if (selected == null) {
            panel.hint(text);
        } else {
            tell(text);
        }
    }

    private static String explanation(Game.Answer answer) {
        return switch (answer) {
            case OK -> "";
            case NOT_ENOUGH_GOLD -> "Not enough gold.";
            case CANNOT_BUILD_HERE -> "You cannot build here.";
            case TOWER_LOCKED -> "Unlock this tower in the menu first.";
            case NO_TOWER_HERE -> "There is no tower here.";
            case NOTHING_TO_CLEAR -> "There is nothing to clear here.";
            case HIGHEST_LEVEL -> "This tower is at its highest level.";
            case WAVE_STILL_ARRIVING -> "Wait until the whole wave is on the road.";
            case NO_MORE_WAVES -> "This is the last wave.";
            case GAME_OVER -> "The game is over.";
        };
    }

    @Override
    public void nextWave() {
        if (!perform(Action.nextWave(game.currentTick()))) {
            return;
        }
        if (Waves.groups(game.map(), game.wave()).stream().anyMatch(g -> g.type() == EnemyType.JUGGERNAUT)) {
            tell("A juggernaut is coming! Its gun knocks out towers for a moment.");
        } else if (game.map().opensRoad(game.wave())) {
            tell("They have found another way in!");
        }
        coming.show(game);
    }

    private void tell(String text) {
        news.setText(text);
        newsTime.playFromStart();
    }

    @Override
    public void choose(TowerType type) {
        if (over) {
            return;
        }
        panel.keepPlaying();
        placing = placing == type ? null : type;
        selected = null;
        panel.hint(placing == null ? "" : type.description() + " Click a free tile to build.");
        refresh();
    }

    @Override
    public void upgrade() {
        if (selectedTower() != null) {
            perform(Action.upgrade(game.currentTick(), selected.x(), selected.y()));
        } else {
            clear();
        }
    }

    private void clear() {
        GameMap.Tile tile = selected;
        if (tile != null && game.obstacles().containsKey(tile)
                && perform(Action.clear(game.currentTick(), tile.x(), tile.y()))) {
            view.cleared(tile);
        }
    }

    @Override
    public void sell() {
        if (selectedTower() != null) {
            perform(Action.sell(game.currentTick(), selected.x(), selected.y()));
        }
    }

    private Tower selectedTower() {
        return selected == null ? null : game.towerAt(selected.x(), selected.y());
    }

    @Override
    public void togglePause() {
        panel.keepPlaying();
        paused = !paused;
        panel.showPaused(paused);
    }

    @Override
    public void changeSpeed() {
        panel.keepPlaying();
        speed = speed % MAX_SPEED + 1;
        panel.showSpeed(speed);
    }

    @Override
    public void giveUp() {
        if (!over) {
            finish();
        }
    }

    /** Puts down the tower in hand and forgets what was selected. */
    private void letGo() {
        placing = null;
        selected = null;
        panel.hint("");
    }

    // ---- Mouse and keys ----

    private void point(MouseEvent event) {
        pointer = view.tileAt(event.getX(), event.getY());
        showCursor();
    }

    private void showCursor() {
        boolean something = pointer != null
                && (game.towerAt(pointer.x(), pointer.y()) != null || game.obstacles().containsKey(pointer));
        view.surface().setCursor(placing != null ? Ui.SWORD : something ? Ui.HAND : Ui.GLOVE);
    }

    private void click(MouseEvent event) {
        if (over) {
            return;
        }
        requestFocus();
        panel.keepPlaying();
        point(event);
        if (event.getButton() != MouseButton.PRIMARY) {
            letGo();
        } else if (pointer != null) {
            clickTile(pointer, event.isShiftDown());
        }
        showCursor();
        refresh();
    }

    /** @param several keeps the tower in hand, to place another one */
    private void clickTile(GameMap.Tile tile, boolean several) {
        if (game.towerAt(tile.x(), tile.y()) != null || game.obstacles().containsKey(tile)) {
            letGo();
            selected = tile;
        } else if (placing == null) {
            letGo();
        } else if (perform(Action.build(game.currentTick(), tile.x(), tile.y(), placing)) && !several) {
            placing = null;
        }
    }

    private void key(KeyEvent event) {
        KeyCode code = event.getCode();
        Runnable command = command(code);
        if (over || command == null || event.isShortcutDown() || event.isAltDown()) {
            return;
        }
        // The system repeats a key that is held down, which would pause and go on, or pick up and put down, in turns.
        if (held.add(code)) {
            command.run();
            showCursor();
        }
        event.consume();
    }

    /** What a key does, or null. */
    private Runnable command(KeyCode code) {
        return switch (code) {
            case SPACE -> this::nextWave;
            case P -> this::togglePause;
            case F -> this::changeSpeed;
            case U -> this::upgrade;
            case C -> this::clear;
            case S -> this::sell;
            case ESCAPE -> () -> {
                letGo();
                refresh();
            };
            default -> code.isDigitKey()
                    ? () -> chooseNumber(code.getName().charAt(code.getName().length() - 1) - '0')
                    : null;
        };
    }

    /** @param number as on the knob of the button, from 1 */
    private void chooseNumber(int number) {
        List<TowerType> types = List.copyOf(game.unlocked());
        if (number >= 1 && number <= types.size()) {
            choose(types.get(number - 1));
        }
    }

    private void refresh() {
        panel.refresh(game, placing, selected, over);
    }
}
