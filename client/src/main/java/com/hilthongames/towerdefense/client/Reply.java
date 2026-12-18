package com.hilthongames.towerdefense.client;

import java.util.Set;

sealed interface Reply<T> {
    record Ok<T>(T value) implements Reply<T> {
    }

    record Refused<T>(String code, String message) implements Reply<T> {
        boolean mayWorkLater() {
            return Set.of(OFFLINE, "unavailable", "server_error", "error").contains(code);
        }
    }

    String OFFLINE = "offline";
}
