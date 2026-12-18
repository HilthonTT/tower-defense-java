package com.hilthongames.towerdefense.backend.modules.staff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.hilthongames.towerdefense.backend.common.auth.LocalTokens;
import com.hilthongames.towerdefense.backend.common.auth.PasswordHasher;
import com.hilthongames.towerdefense.backend.common.db.Db;
import java.time.Clock;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class StaffModuleTest {
    private static final byte[] SECRET = new byte[LocalTokens.MIN_SECRET_BYTES];

    /** Without a database: these cases must be refused before any query. */
    private static StaffModule module(LocalTokens tokens) {
        try (PasswordHasher hasher = new PasswordHasher()) {
            return new StaffModule(new Db(null), Clock.systemUTC(), hasher, tokens);
        }
    }

    @Test
    void playerTokensCannotBeUsedForStaff() {
        LocalTokens players = new LocalTokens(SECRET, LocalTokens.PLAYERS, 60);
        assertThrows(IllegalArgumentException.class, () -> module(players));
        assertEquals(Optional.empty(), module(new LocalTokens(SECRET, LocalTokens.STAFF, 60)).callerFor(players.issue("anyone", 0)));
    }

    @Test
    void brokenSubjectIsRefusedInsteadOfFailing() {
        LocalTokens tokens = new LocalTokens(SECRET, LocalTokens.STAFF, 60);
        assertEquals(Optional.empty(), module(tokens).callerFor(tokens.issue("not-an-id", 0)));
    }
}
