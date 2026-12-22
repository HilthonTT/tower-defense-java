package com.hilthongames.towerdefense.client.ui;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

/** The fonts that come with the game, so it looks the same on every computer. */
public final class Fonts {
    private static final String TITLES = "Lilita One";
    /** What the files of Nunito call themselves, although they hold the regular and bold weights. */
    private static final String TEXT = "Nunito ExtraLight";

    static {
        load("LilitaOne-Regular", TITLES);
        load("Nunito-Regular", TEXT);
        load("Nunito-Bold", TEXT);
    }

    private Fonts() {
    }

    /** Call before the first screen: the style sheet names these fonts, but cannot find them by itself. */
    public static void load() {
        // The work is done once, when this class loads.
    }

    /** For text that is drawn on the battlefield, where the style sheet does not reach. */
    public static Font bold(double size) {
        return Font.font(TEXT, FontWeight.BOLD, size);
    }

    /** Checks the family too: with a wrong name JavaFX quietly uses the font of the system. */
    private static void load(String name, String family) {
        try (InputStream file = Fonts.class.getResourceAsStream("/assets/fonts/" + name + ".ttf")) {
            Font font = file == null ? null : Font.loadFont(file, 0);
            if (font == null || !font.getFamily().equals(family)) {
                throw new IllegalStateException("Cannot load the font " + name + " as " + family + ": " + font);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
