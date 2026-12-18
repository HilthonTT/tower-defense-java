package com.hilthongames.towerdefense.backend;

import com.hilthongames.towerdefense.backend.common.auth.AdminKey;
import com.hilthongames.towerdefense.backend.common.auth.Caller;
import com.hilthongames.towerdefense.backend.common.web.Authenticator;
import com.hilthongames.towerdefense.backend.modules.players.PlayersModule;
import com.hilthongames.towerdefense.backend.modules.staff.StaffModule;
import java.util.Optional;
import java.util.UUID;

/** Asks the module that issued a token who it belongs to; the admin key goes before a staff token. */
record AppAuthenticator(AdminKey adminKey, PlayersModule players, StaffModule staff) implements Authenticator {
    @Override
    public Optional<UUID> playerFor(String bearerToken) {
        return players.playerFor(bearerToken);
    }

    @Override
    public Optional<Caller> callerFor(String apiKey, String bearerToken) {
        if (adminKey.matches(apiKey)) {
            return Optional.of(Caller.adminKey());
        }
        return Optional.ofNullable(bearerToken).flatMap(staff::callerFor);
    }
}
