package com.hilthongames.towerdefense.backend.common.auth;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PasswordHasherTest {
    @Test
    void onlyTheRightPasswordMatches() {
        try (PasswordHasher hasher = new PasswordHasher()) {
            String hash = hasher.hash("correct horse");
            assertTrue(hasher.verify("correct horse", hash));
            assertFalse(hasher.verify("wrong horse", hash));
            assertFalse(hasher.verify("correct horse", null));
        }
    }

    @Test
    void missingAndOverlongPasswordsNeverMatch() {
        try (PasswordHasher hasher = new PasswordHasher()) {
            String tooLong = "x".repeat(PasswordHasher.MAX_LENGTH + 1);
            assertFalse(hasher.verify(null, hasher.hash("")));
            assertFalse(hasher.verify(tooLong, hasher.hash("")));
            assertFalse(hasher.verify(tooLong, hasher.hash(tooLong)));
        }
    }
}
