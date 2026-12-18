package com.hilthongames.towerdefense.client;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/** The game's window. It is still empty: the screens go here. */
public final class App extends Application {
    @Override
    public void start(Stage stage) {
        stage.setTitle("Tower Defense");
        stage.setScene(new Scene(new StackPane(), 960, 640));
        stage.show();
    }
}
