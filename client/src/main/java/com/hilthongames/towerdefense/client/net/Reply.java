package com.hilthongames.towerdefense.client.net;

import java.util.Set;

/** What came back from the backend: a value, or the reason there is none. */
public sealed interface Reply<T> {
    /** The server could not be reached. */
    String OFFLINE = "offline";
    /** The server answered, but not in a way this game understands. */
    String ERROR = "error";
    /** The game could not make the request; trying again gives the same result. */
    String CLIENT_ERROR = "client_error";

    record Ok<T>(T value) implements Reply<T> {
    }

    /** @param code fixed text that the game can check: one of the above, or a code from the backend */
    record Refused<T>(String code, String message) implements Reply<T> {
        private static final Set<String> TEMPORARY = Set.of(OFFLINE, ERROR, "unavailable", "server_error",
                "too_many_attempts");

        public boolean mayWorkLater() {
            return TEMPORARY.contains(code);
        }
    }
}
