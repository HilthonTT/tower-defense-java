package com.hilthongames.towerdefense.backend;

import com.hilthongames.towerdefense.backend.common.events.EventBus;
import java.time.Clock;

/** Starts the backend with the settings from the environment. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        Config config;
        try {
            config = Config.from(System.getenv());
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(1);
            return;
        }
        App app = new App(config, Clock.systemUTC(), EventBus.Options.DEFAULT);
        Runtime.getRuntime().addShutdownHook(new Thread(app::close, "shutdown"));
        app.start();
    }
}
