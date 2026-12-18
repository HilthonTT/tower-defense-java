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
    void aNumberIsNotTheNameOfAnEnumValue() {
        // Used to pick the value by its position, so {"role": 0} made an owner.
        record Wanted(Thread.State state) {
        }
        assertEquals(new Wanted(Thread.State.NEW), Json.readRequest("{\"state\":\"NEW\"}".getBytes(StandardCharsets.UTF_8), Wanted.class).orThrow());
        for (String json : new String[] {"{\"state\":0}", "{\"state\":\"0\"}"}) {
            assertInstanceOf(Result.Failure.class, Json.readRequest(json.getBytes(StandardCharsets.UTF_8), Wanted.class), json);
        }
    }

    @Test
    void aBadTimeIsTheCallersMistake() {
        for (String json : new String[] {"{\"at\":\"yesterday\"}", "{\"at\":12}", "{\"at\":{}}"}) {
            Result.Failure<At> failure = assertInstanceOf(Result.Failure.class, read(json), json);
            assertEquals(400, failure.error().status(), json);
        }
    }
}
