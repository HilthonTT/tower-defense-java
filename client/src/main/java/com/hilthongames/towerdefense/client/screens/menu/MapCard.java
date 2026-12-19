package com.hilthongames.towerdefense.client.screens.menu;

import com.hilthongames.towerdefense.client.landscape.Ground;
import com.hilthongames.towerdefense.client.net.Server;
import com.hilthongames.towerdefense.client.ui.Ui;
import com.hilthongames.towerdefense.rules.GameMap;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.VBox;

/** One map to choose: its picture, how hard it is and the player's best result. */
final class MapCard extends VBox {
    private static final double PREVIEW = 212;

    private final Label result = Ui.label("", "quiet");

    MapCard(GameMap map, Runnable play) {
        super(6);
        ImageView preview = new ImageView(Ground.picture(map));
        preview.setFitWidth(PREVIEW);
        preview.setPreserveRatio(true);
        Label description = Ui.label(map.description(), "quiet");
        description.setMaxWidth(PREVIEW);
        getChildren().addAll(preview, Ui.label(map.title(), "heading"), Ui.label(map.difficulty(), "gold"),
                description, Ui.spacer(), result, Ui.wide(Ui.button("Play", play, "primary")));
        getStyleClass().add("card");
    }

    void showBest(Server.Best best) {
        result.setText(Ui.stars(best.stars()) + "  " + Ui.number(best.score()));
    }
}
