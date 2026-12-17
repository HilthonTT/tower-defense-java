package com.hilthongames.towerdefense.backend;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ConfigTest {
    @Test
    void secretsNeverShowInToString() {
        String key = "k".repeat(40);
        Config config = Config.from(Map.of("ADMIN_API_KEY", key, "DATABASE_URL", "jdbc:postgresql://db/game",
                "DATABASE_USER", "game", "DATABASE_PASSWORD", "hunter2-secret"));
        String text = config.toString();
        assertFalse(text.contains(key), text);
        assertFalse(text.contains("hunter2-secret"), text);
    }
}
