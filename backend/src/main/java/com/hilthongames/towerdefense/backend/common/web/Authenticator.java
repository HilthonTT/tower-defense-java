package com.hilthongames.towerdefense.backend.common.web;

import java.util.Optional;
import java.util.UUID;

import com.hilthongames.towerdefense.backend.common.auth.Caller;

public interface Authenticator {
    /** The player a token belongs to, or empty when it is no longer valid. */
    Optional<UUID> playerFor(String bearerToken);

    /** Who holds the admin key or staff token, or empty. Either may be null. */
    Optional<Caller> callerFor(String apiKey, String bearerToken);
}
