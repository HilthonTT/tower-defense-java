package com.hilthongames.towerdefense.backend.common.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * The key from the settings that may do everything, for the first staff account
 * and for scripts.
 */
public final class AdminKey {
    private final byte[] key;

    public AdminKey(final String key) {
        this.key = key.getBytes(StandardCharsets.UTF_8);
    }

    public boolean matches(String candidate) {
        return candidate != null && MessageDigest.isEqual(key, candidate.getBytes(StandardCharsets.UTF_8));
    }
}
