package com.hilthongames.towerdefense.client.ui;

import java.util.Locale;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.ImageCursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ProgressBar;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Small building blocks that the screens share. */
public final class Ui {
    /** The glove, for everything that does nothing when clicked. */
    public static final Cursor GLOVE = cursor("cursorGauntlet_bronze");
    /** For buttons and towers. */
    public static final Cursor HAND = cursor("cursorHand_beige");
    /** While choosing where to build. */
    public static final Cursor SWORD = cursor("cursorSword_gold");

    private Ui() {
    }

    public static Label label(String text, String... styles) {
        Label label = new Label(text);
        label.getStyleClass().addAll(styles);
        label.setWrapText(true);
        return label;
    }

    public static Button button(String text, Runnable action, String... styles) {
        Button button = new Button(text);
        button.getStyleClass().addAll(styles);
        button.setOnAction(event -> action.run());
        button.setCursor(HAND);
        return button;
    }

    /** A picture from Kenney's UI pack. */
    public static ImageView picture(String name) {
        return new ImageView(Ui.class.getResource("/assets/ui/" + name + ".png").toExternalForm());
    }

    private static Cursor cursor(String name) {
        return new ImageCursor(picture(name).getImage(), 2, 2); // the finger or point is at the top left
    }

    /** A number on a round wooden knob, for the key that does the same. */
    public static Node badge(int number) {
        StackPane badge = new StackPane(picture("buttonRound_brown"), label(Integer.toString(number), "badge"));
        badge.setMinWidth(35);
        return badge;
    }

    /** A bar that shows how full something is. */
    public static ProgressBar bar(String style) {
        ProgressBar bar = new ProgressBar(0);
        bar.getStyleClass().add(style);
        return bar;
    }

    /** Takes no room while it has nothing to say. */
    public static Label message(String... styles) {
        Label message = label("", styles);
        message.managedProperty().bind(message.textProperty().isNotEmpty());
        message.visibleProperty().bind(message.managedProperty());
        return message;
    }

    public static Button wide(Button button) {
        button.setMaxWidth(Double.MAX_VALUE);
        return button;
    }

    public static HBox row(double gap, Node... nodes) {
        HBox row = new HBox(gap, nodes);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    public static VBox column(double gap, Node... nodes) {
        return new VBox(gap, nodes);
    }

    public static Region spacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        VBox.setVgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    /** Gives a style to a node or takes it away. */
    public static void mark(Node node, String style, boolean on) {
        if (!on) {
            node.getStyleClass().remove(style);
        } else if (!node.getStyleClass().contains(style)) {
            node.getStyleClass().add(style);
        }
    }

    /** Only touches what changed, for texts that are set every frame. */
    public static void set(Labeled control, String text) {
        if (!text.equals(control.getText())) {
            control.setText(text);
        }
    }

    /** Without it, the node takes no room either. */
    public static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    public static String number(long value) {
        return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }

    public static String stars(int count) {
        return "★".repeat(count) + "☆".repeat(3 - count);
    }
}
