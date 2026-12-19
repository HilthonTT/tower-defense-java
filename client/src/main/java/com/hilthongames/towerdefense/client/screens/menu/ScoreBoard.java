package com.hilthongames.towerdefense.client.screens.menu;

import com.hilthongames.towerdefense.client.net.Reply;
import com.hilthongames.towerdefense.client.net.Server;
import com.hilthongames.towerdefense.client.ui.Ui;
import com.hilthongames.towerdefense.rules.GameMap;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;

/** The best scores of one map, with a tab for every map and one for this week only. */
final class ScoreBoard extends VBox {
    private static final String ALL_TIME = "all-time";
    private static final String WEEKLY = "weekly";

    /** Null without an account. */
    private final Server server;
    private final Consumer<Reply.Refused<?>> refused;
    private final Map<GameMap, Button> tabs = new EnumMap<>(GameMap.class);
    private final Button thisWeek = Ui.button("This week", this::switchPeriod, "tab");
    private final VBox scores = Ui.column(6);
    private GameMap map = GameMap.BORDERLAND;
    private String period = ALL_TIME;

    /** @param refused told when the scores cannot be loaded */
    ScoreBoard(Server server, Consumer<Reply.Refused<?>> refused) {
        super(8);
        this.server = server;
        this.refused = refused;
        FlowPane row = new FlowPane(6, 6);
        for (GameMap choice : GameMap.values()) {
            Button tab = Ui.button(choice.title(), () -> choose(choice), "tab");
            tabs.put(choice, tab);
            row.getChildren().add(tab);
        }
        row.getChildren().add(thisWeek);
        row.setDisable(server == null);
        getStyleClass().add("card");
        getChildren().addAll(Ui.label("Best scores", "heading"), row, scores);
        load();
    }

    private void choose(GameMap choice) {
        map = choice;
        load();
    }

    private void switchPeriod() {
        period = period.equals(WEEKLY) ? ALL_TIME : WEEKLY;
        load();
    }

    private void load() {
        tabs.forEach((choice, tab) -> Ui.mark(tab, "chosen", choice == map));
        Ui.mark(thisWeek, "chosen", period.equals(WEEKLY));
        if (server == null) {
            say("Sign in to earn coins, unlock towers and join the rankings.");
            return;
        }
        // The scores of the last tab must not stay under the name of this one.
        say("Loading...");
        GameMap askedMap = map;
        String askedPeriod = period;
        server.leaderboard(askedMap, askedPeriod, reply -> {
            if (askedMap != map || !askedPeriod.equals(period)) {
                return; // Another tab was chosen in the meantime.
            }
            switch (reply) {
                case Reply.Ok<Server.Board> ok -> show(ok.value().entries());
                case Reply.Refused<Server.Board> failure -> {
                    say("The scores could not be loaded.");
                    refused.accept(failure);
                }
            }
        });
    }

    private void show(List<Server.Entry> entries) {
        if (entries.isEmpty()) {
            say("Nobody has played this map yet.");
            return;
        }
        scores.getChildren().clear();
        for (Server.Entry entry : entries) {
            Label rank = Ui.label(entry.rank() + ".", "quiet");
            rank.setMinWidth(28);
            scores.getChildren().add(Ui.row(10, rank, Ui.label(entry.username() == null ? "..." : entry.username()),
                    Ui.spacer(), Ui.label(Ui.number(entry.bestScore()), "gold")));
        }
    }

    private void say(String text) {
        scores.getChildren().setAll(Ui.label(text, "quiet"));
    }
}
