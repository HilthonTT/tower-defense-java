package com.hilthongames.towerdefense.backend.common.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;

/**
 * Argon2id password hashes (19 MiB, 2 passes). Hashing runs on one real thread
 * per processor: it would block the
 * small pool behind the virtual threads, and this also limits how much memory
 * many sign-ins at once can take.
 */
public final class PasswordHasher implements AutoCloseable {
    /** Longer passwords never match, so hashing them cannot be used to waste time. */
    public static final int MAX_LENGTH = 128;

    private static final String PREFIX = "$argon2id$v=19$m=19456,t=2,p=1$";
    private static final byte[] NO_SALT = new byte[16];

    private final SecureRandom random = new SecureRandom();
    private final ExecutorService threads = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors(),
            Thread.ofPlatform().daemon().name("password-", 0).factory());

    public String hash(final String password) {
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        Base64.Encoder base64 = Base64.getEncoder().withoutPadding();
        return PREFIX + base64.encodeToString(salt) + "$" + base64.encodeToString(derive(password, salt));
    }

    /**
     * Takes equally long when there is no hash, so the time does not reveal which
     * accounts exist. A missing or overlong password never matches.
     */
    public boolean verify(final String password, final String hash) {
        final boolean usable = password != null && password.length() <= MAX_LENGTH;
        final String candidate = usable ? password : "";
        if (hash == null) {
            derive(candidate, NO_SALT);
            return false;
        }
        if (!hash.startsWith(PREFIX)) {
            throw new IllegalStateException("Unknown password hash format");
        }
        final String[] parts = hash.substring(PREFIX.length()).split("\\$");
        final byte[] salt;
        final byte[] expected;
        try {
            if (parts.length != 2) {
                throw new IllegalArgumentException("expected salt$hash");
            }
            salt = Base64.getDecoder().decode(parts[0]);
            expected = Base64.getDecoder().decode(parts[1]);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Malformed password hash", e);
        }
        return MessageDigest.isEqual(expected, derive(candidate, salt)) && usable;
    }

    private byte[] derive(final String password, final byte[] salt) {
        return CompletableFuture.supplyAsync(() -> {
            Argon2BytesGenerator argon2 = new Argon2BytesGenerator();
            argon2.init(new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                    .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                    .withMemoryAsKB(19_456)
                    .withIterations(2)
                    .withParallelism(1)
                    .withSalt(salt)
                    .build());
            byte[] output = new byte[32];
            argon2.generateBytes(password.getBytes(StandardCharsets.UTF_8), output);
            return output;
        }, threads).join();
    }

    @Override
    public void close() {
        threads.close();
    }
}
