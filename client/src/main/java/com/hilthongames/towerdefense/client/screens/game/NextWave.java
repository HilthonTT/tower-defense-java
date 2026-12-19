package com.hilthongames.towerdefense.client.screens.game;

import com.hilthongames.towerdefense.client.graphics.Tiles;
import com.hilthongames.towerdefense.client.ui.Ui;
import com.hilthongames.towerdefense.rules.EnemyType;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.Waves;
import java.util.EnumMap;
import java.util.Map;
import javafx.geometry.Pos;
import javafx.scene.layout.HBox;

/** Shows what the next wave brings. */
final class NextWave extends HBox {
    NextWave() {
        super(4);
        setAlignment(Pos.CENTER_LEFT);
        getStyleClass().add("inset");
        setMaxSize(USE_PREF_SIZE, USE_PREF_SIZE);
        setMouseTransparent(true);
    }

    void show(Game game) {
        getChildren().clear();
        setVisible(game.wave() < Waves.COUNT);
        if (game.wave() == Waves.COUNT) {
            return;
        }
        Map<EnemyType, Integer> counts = new EnumMap<>(EnemyType.class);
        Waves.groups(game.map(), game.wave() + 1)
                .forEach(group -> counts.merge(group.type(), group.count(), Integer::sum));
        getChildren().add(Ui.label("Next", "strong"));
        counts.forEach((type, count) -> getChildren().addAll(
                Tiles.icon(type, type == EnemyType.JUGGERNAUT ? 52 : 40), Ui.label("× " + count, "strong")));
    }
}
