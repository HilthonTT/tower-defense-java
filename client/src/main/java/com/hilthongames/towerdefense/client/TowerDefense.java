package com.hilthongames.towerdefense.client;

import com.hilthongames.towerdefense.client.graphics.Tiles;
import com.hilthongames.towerdefense.client.net.Server;
import com.hilthongames.towerdefense.client.screens.Navigator;
import com.hilthongames.towerdefense.client.screens.game.GameScreen;
import com.hilthongames.towerdefense.client.screens.login.LoginScreen;
import com.hilthongames.towerdefense.client.screens.menu.MenuScreen;
import com.hilthongames.towerdefense.client.ui.Fonts;
import com.hilthongames.towerdefense.client.ui.Ui;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.TowerType;
import java.util.Objects;
import java.util.Set;
import javafx.application.Application;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

/** The window, and the way from one screen to the next. */
public final class TowerDefense extends Application implements Navigator {
    private Scene scene;
    private GameScreen playing;
    /** Null while playing without an account. */
    private Server server;

    @Override
    public void start(Stage stage) {
        Fonts.load();
        scene = new Scene(new LoginScreen(this), 1300, 704);
        scene.getStylesheets().add(
                Objects.requireNonNull(getClass().getResource("/assets/style.css"), "style.css").toExternalForm());
        scene.setCursor(Ui.GLOVE);
        stage.setTitle("Tower Defense");
        stage.getIcons().add(Tiles.get(249));
        stage.setMinWidth(900);
        stage.setMinHeight(720);
        stage.setScene(scene);
        stage.show();
    }

    @Override
    public void showLogin() {
        server = null;
        show(new LoginScreen(this));
    }

    @Override
    public void showMenu(Server signedIn) {
        server = signedIn;
        show(new MenuScreen(this, signedIn));
    }

    @Override
    public void showMenu() {
        showMenu(server);
    }

    @Override
    public void play(GameMap map, Set<TowerType> towers, String run) {
        GameScreen screen = new GameScreen(this, server, map, towers, run);
        show(screen);
        playing = screen;
        screen.begin();
    }

    private void show(Parent screen) {
        if (playing != null) {
            playing.end();
            playing = null;
        }
        scene.setRoot(screen);
        screen.requestFocus();
    }
}
