package com.hilthongames.towerdefense.client.screens.login;

import com.hilthongames.towerdefense.client.graphics.Tiles;
import com.hilthongames.towerdefense.client.net.Reply;
import com.hilthongames.towerdefense.client.net.Server;
import com.hilthongames.towerdefense.client.screens.Navigator;
import com.hilthongames.towerdefense.client.ui.Ui;
import java.util.function.Consumer;
import java.util.prefs.Preferences;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Sign in, make an account, or play without one. */
public final class LoginScreen extends StackPane {
    private static final Preferences SAVED = Preferences.userRoot()
            .node("com/hilthongames/towerdefense/client");
    private static final String DEFAULT_SERVER = "http://localhost:8080";

    private final Navigator app;
    private final TextField name = new TextField(SAVED.get("name", ""));
    private final PasswordField password = new PasswordField();
    private final TextField address = new TextField(SAVED.get("server", DEFAULT_SERVER));
    private final Label message = Ui.message("error");
    private final Button signIn = Ui.wide(Ui.button("Sign in", () -> submit(false), "primary"));
    private final Button register = Ui.wide(Ui.button("Create account", () -> submit(true)));

    public LoginScreen(Navigator app) {
        this.app = app;
        getStyleClass().add("backdrop");
        name.setPromptText("Name");
        password.setPromptText("Password (8 characters or more)");
        signIn.setDefaultButton(true);
        VBox card = Ui.column(12,
                Ui.row(14, Tiles.view(250, 72), Ui.column(0, Ui.label("Tower Defense", "title"),
                        Ui.label("Hold the road for 20 waves.", "quiet"))),
                name, password, signIn, register, message,
                Ui.label("Server", "quiet"), address,
                Ui.wide(Ui.button("Play without an account", () -> app.showMenu(null), "plain")));
        card.getStyleClass().add("card");
        card.setMaxSize(430, USE_PREF_SIZE);
        setAlignment(card, Pos.CENTER);
        getChildren().add(card);
    }

    private void submit(boolean newAccount) {
        Server server;
        try {
            server = new Server(address.getText());
        } catch (IllegalArgumentException e) {
            message.setText("The server address is not valid. Example: " + DEFAULT_SERVER);
            return;
        }
        busy(true);
        Consumer<Reply<Server.Session>> then = reply -> {
            if (getScene() == null) {
                return; // The player did not wait for the answer and went on without an account.
            }
            busy(false);
            switch (reply) {
                case Reply.Ok<Server.Session> ok -> {
                    SAVED.put("name", name.getText().strip());
                    SAVED.put("server", address.getText().strip());
                    app.showMenu(server);
                }
                case Reply.Refused<Server.Session> refused -> message.setText(refused.message());
            }
        };
        if (newAccount) {
            server.register(name.getText().strip(), password.getText(), then);
        } else {
            server.login(name.getText().strip(), password.getText(), then);
        }
    }

    private void busy(boolean busy) {
        message.setText(busy ? "Connecting ..." : "");
        signIn.setDisable(busy);
        register.setDisable(busy);
    }
}
