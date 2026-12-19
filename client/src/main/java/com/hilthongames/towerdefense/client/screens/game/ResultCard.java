package com.hilthongames.towerdefense.client.screens.game;

import com.hilthongames.towerdefense.client.net.Reply;
import com.hilthongames.towerdefense.client.net.Server;
import com.hilthongames.towerdefense.client.ui.Ui;
import com.hilthongames.towerdefense.rules.Action;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.Waves;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Covers the battlefield when the game is over, and sends the result to the backend. */
final class ResultCard extends StackPane {
    private final Label reward = Ui.label("", "gold");
    private final Button again = Ui.wide(Ui.button("Send again", this::send, "primary"));
    private final Server server;
    private final String run;
    private final int ticks;
    private final List<Action> actions;

    /**
     * @param server  null without an account
     * @param run     the backend's id for this game, or null when it does not count
     * @param actions everything the player did
     */
    ResultCard(Game game, Server server, String run, List<Action> actions, Runnable toMenu) {
        this.server = server;
        this.run = run;
        this.actions = List.copyOf(actions);
        ticks = game.currentTick();
        Label title = Ui.label(game.state() == Game.State.WON ? "Victory" : "Defeat", "title");
        Label text = Ui.label("Waves cleared: " + game.wavesCleared() + " of " + Waves.COUNT + "\nScore: "
                + Ui.number(game.score()));
        VBox card = Ui.column(12, title, Ui.label(Ui.stars(game.stars()), "stars"), text, reward, again,
                Ui.wide(Ui.button("Back to the menu", toMenu)));
        card.getStyleClass().add("card");
        card.setAlignment(Pos.CENTER);
        card.setMaxSize(340, USE_PREF_SIZE);
        getStyleClass().add("shade");
        getChildren().add(card);
        Ui.show(again, false);
        if (run == null) {
            reward.setText("This game does not count for coins or rankings.");
        } else {
            send();
        }
    }

    private void send() {
        reward.setText("Checking the result ...");
        Ui.show(again, false);
        server.finish(run, ticks, actions, reply -> {
            switch (reply) {
                case Reply.Ok<Server.Run> ok -> reward.setText(
                        "+" + ok.value().coins() + " coins   +" + ok.value().xp() + " XP");
                case Reply.Refused<Server.Run> refused -> {
                    reward.setText(refused.message());
                    Ui.show(again, refused.mayWorkLater());
                }
            }
        });
    }
}
