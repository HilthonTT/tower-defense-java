package com.hilthongames.towerdefense.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ConfigTest {
    private static final Map<String, String> REQUIRED = Map.of("ADMIN_API_KEY", "k".repeat(40),
            "DATABASE_URL", "jdbc:postgresql://db/game", "DATABASE_USER", "game",
            "DATABASE_PASSWORD", "hunter2-secret");

    private static Config with(String name, String value) {
        Map<String, String> env = new HashMap<>(REQUIRED);
        env.put(name, value);
        return Config.from(env);
    }

    @Test
    void secretsNeverShowInToString() {
        String text = Config.from(REQUIRED).toString();
        assertFalse(text.contains(REQUIRED.get("ADMIN_API_KEY")), text);
        assertFalse(text.contains(REQUIRED.get("DATABASE_PASSWORD")), text);
    }

    @Test
    void theTelemetryEndpointMustBeAWebAddress() {
        String name = "OTEL_EXPORTER_OTLP_ENDPOINT";
        assertEquals("http://monitoring:4318", with(name, "http://monitoring:4318").telemetry().endpoint());
        // Used to start, and then silently drop every trace, log line and metric.
        for (String wrong : List.of("monitoring:4318", "grpc://monitoring:4317", "http://")) {
            assertThrows(IllegalArgumentException.class, () -> with(name, wrong), wrong);
        }
    }
}
