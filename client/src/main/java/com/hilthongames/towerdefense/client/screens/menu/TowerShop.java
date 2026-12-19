package com.hilthongames.towerdefense.client.screens.menu;

import com.hilthongames.towerdefense.client.graphics.Tiles;
import com.hilthongames.towerdefense.client.net.Server;
import com.hilthongames.towerdefense.client.ui.Ui;
import com.hilthongames.towerdefense.rules.TowerType;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** The towers: which ones the player has, and what the others cost. */
final class TowerShop extends VBox {
    private final Consumer<TowerType> buy;
    private Set<TowerType> owned = EnumSet.noneOf(TowerType.class);
    private List<Server.Offer> offers = List.of();

    /** @param buy what to do when the player wants to unlock a tower */
    TowerShop(Consumer<TowerType> buy) {
        super(10);
        this.buy = buy;
        getStyleClass().add("card");
        Arrays.stream(TowerType.values()).filter(TowerType::starter).forEach(owned::add);
        refresh();
    }

    /** What a game without an account is played with. */
    Set<TowerType> owned() {
        return owned;
    }

    void showOwned(TowerType[] towers) {
        owned = EnumSet.noneOf(TowerType.class);
        owned.addAll(Arrays.asList(towers));
        refresh();
    }

    void showOffers(Server.Offer[] newOffers) {
        offers = List.of(newOffers);
        refresh();
    }

    /** Also makes the buttons work again after a purchase was refused. */
    void refresh() {
        VBox rows = Ui.column(8);
        for (TowerType tower : TowerType.values()) {
            VBox text = Ui.column(0, Ui.label(tower.title(), "strong"), Ui.label(tower.description(), "quiet"));
            HBox.setHgrow(text, Priority.ALWAYS);
            rows.getChildren().add(Ui.row(12, Tiles.icon(tower, 48), text, state(tower)));
        }
        getChildren().setAll(Ui.label("Towers", "heading"), rows);
    }

    private Node state(TowerType tower) {
        if (owned.contains(tower)) {
            return Ui.row(6, Ui.picture("iconCheck_bronze"), Ui.label("Unlocked", "good"));
        }
        for (Server.Offer offer : offers) {
            if (offer.tower() == tower) {
                return price(offer);
            }
        }
        return Ui.row(6, Ui.picture("iconCross_brown"), Ui.label("Locked", "quiet"));
    }

    private Button price(Server.Offer offer) {
        Button button = Ui.button(Ui.number(offer.price()) + " " + offer.currency(), () -> buy.accept(offer.tower()));
        // Not twice while the server is busy with it.
        button.addEventHandler(ActionEvent.ACTION, event -> button.setDisable(true));
        button.setMinWidth(USE_PREF_SIZE);
        return button;
    }
}
