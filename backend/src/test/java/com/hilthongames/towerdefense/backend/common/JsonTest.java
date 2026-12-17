package com.hilthongames.towerdefense.backend.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class JsonTest {
    record At(Instant at) {
    }

    private static Result<At> read(String json) {
        return Json.readRequest(json.getBytes(StandardCharsets.UTF_8), At.class);
    }

    @Test
    void readsATime() {
        assertEquals(new At(Instant.parse("2026-01-31T12:00:00Z")), read("{\"at\":\"2026-01-31T12:00:00Z\"}").orThrow());
    }

    @Test
    void aBadTimeIsTheCallersMistake() {
        for (String json : new String[] {"{\"at\":\"yesterday\"}", "{\"at\":12}", "{\"at\":{}}"}) {
            Result.Failure<At> failure = assertInstanceOf(Result.Failure.class, read(json), json);
            assertEquals(400, failure.error().status(), json);
        }
    }
}
