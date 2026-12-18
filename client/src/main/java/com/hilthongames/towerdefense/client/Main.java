package com.hilthongames.towerdefense.client;

import javafx.application.Application;

/** Separate from {@link App}: Java refuses to start an Application class when JavaFX is on the class path. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        Application.launch(App.class, args);
    }
}
