package com.hilthongames.towerdefense.client.screens.menu;

import com.hilthongames.towerdefense.client.net.Reply;
import com.hilthongames.towerdefense.client.net.Server;
import com.hilthongames.towerdefense.client.screens.Navigator;
import com.hilthongames.towerdefense.client.ui.Ui;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.TowerType;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Choose a map, unlock towers and see the best scores. */
public final class MenuScreen extends BorderPane {
    private final Navigator app;
    /** Null without an account. */
    private final Server server;
    private final Label message = Ui.message("error", "inset");
    private final Label player;
    private final ProgressBar experience = Ui.bar("experience");
    private final Label wallet = Ui.message("gold", "inset");
    private final Map<GameMap, MapCard> maps = new EnumMap<>(GameMap.class);
    private final TowerShop shop = new TowerShop(this::unlock);
    private boolean starting;

    /** @param server null to play without an account */
    public MenuScreen(Navigator app, Server server) {
        this.app = app;
        this.server = server;
        player = Ui.label(server == null ? "Playing without an account" : "Loading...", "heading");
        getStyleClass().add("backdrop");
        setTop(topBar());

        HBox mapRow = new HBox(10);
        for (GameMap map : GameMap.values()) {
            MapCard card = new MapCard(map, () -> play(map));
            HBox.setHgrow(card, Priority.ALWAYS);
            maps.put(map, card);
            mapRow.getChildren().add(card);
        }
        ScoreBoard scores = new ScoreBoard(server, this::explain);
        for (VBox card : List.of(shop, scores)) {
            HBox.setHgrow(card, Priority.ALWAYS);
            card.setPrefWidth(460);
        }
        VBox content = Ui.column(16, mapRow, new HBox(16, shop, scores));
        content.getStyleClass().add("content");
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        setCenter(scroll);
        if (server != null) {
            load();
        }
    }

    private HBox topBar() {
        experience.setPrefWidth(160);
        experience.setVisible(server != null);
        HBox bar = Ui.row(16, player, experience, wallet, Ui.spacer(), message,
                Ui.button(server == null ? "Sign in" : "Sign out", app::showLogin));
        bar.getStyleClass().add("bar");
        return bar;
    }

    private void play(GameMap map) {
        if (server == null) {
            app.play(map, shop.owned(), null);
            return;
        }
        if (starting) {
            return;
        }
        starting = true;
        message.setText("");
        server.start(map, reply -> {
            starting = false;
            handle(reply, run -> app.play(map, Set.copyOf(run.towers()), run.id()));
        });
    }

    private void unlock(TowerType tower) {
        message.setText("");
        server.unlock(tower, reply -> {
            shop.refresh();
            handle(reply, owned -> {
                shop.showOwned(owned);
                loadPlayer();
            });
        });
    }

    // ---- From the backend ----

    private void load() {
        loadPlayer();
        server.best(reply -> handle(reply, all -> {
            for (Server.Best best : all) {
                GameMap.byId(best.map()).ifPresent(map -> maps.get(map).showBest(best));
            }
        }));
        server.shop(reply -> handle(reply, shop::showOffers));
        server.towers(reply -> handle(reply, shop::showOwned));
    }

    private void loadPlayer() {
        server.me(reply -> handle(reply, me -> {
            player.setText(me.username() + "  ·  level " + me.level());
            experience.setProgress(me.nextLevelXp() == null ? 1
                    : (double) (me.xp() - me.levelXp()) / (me.nextLevelXp() - me.levelXp()));
        }));
        server.wallet(reply -> handle(reply,
                money -> wallet.setText(Ui.number(money.coins()) + " coins   " + Ui.number(money.gems()) + " gems")));
    }

    private <T> void handle(Reply<T> reply, Consumer<T> then) {
        if (getScene() == null) {
            return; // The player has left this screen; a late answer must not bring them back.
        }
        switch (reply) {
            case Reply.Ok<T> ok -> then.accept(ok.value());
            case Reply.Refused<T> refused -> explain(refused);
        }
    }

    private void explain(Reply.Refused<?> refused) {
        message.setText(refused.code().equals("unauthorized") ? "Your session has ended. Please sign in again."
                : refused.message());
    }
}
