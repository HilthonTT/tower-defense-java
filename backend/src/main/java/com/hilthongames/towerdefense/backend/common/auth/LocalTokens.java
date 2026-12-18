package com.hilthongames.towerdefense.backend.common.auth;

import java.util.Optional;
import org.jose4j.jwa.AlgorithmConstraints;
import org.jose4j.jwa.AlgorithmConstraints.ConstraintType;
import org.jose4j.jws.AlgorithmIdentifiers;
import org.jose4j.jws.JsonWebSignature;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.jwt.MalformedClaimException;
import org.jose4j.jwt.consumer.InvalidJwtException;
import org.jose4j.jwt.consumer.JwtConsumer;
import org.jose4j.jwt.consumer.JwtConsumerBuilder;
import org.jose4j.keys.HmacKey;
import org.jose4j.lang.JoseException;

/** Tokens this backend issues after a password sign-in, signed with HS512. */
public final class LocalTokens implements Tokens {
    private static final String ISSUER = "game-backend";
    /** Staff tokens and player tokens must never be accepted for one another. */
    public static final String STAFF = "game-backend-staff";
    public static final String PLAYERS = "game-backend-players";

    private final HmacKey key;
    private final JwtConsumer consumer;
    private final String audience;
    private final int minutes;

    /** HS512 needs a key of at least 512 bits. */
    public static final int MIN_SECRET_BYTES = 64;

    /**
     * @param audience {@link #STAFF} or {@link #PLAYERS}
     * @param minutes  how long a token is valid
     */
    public LocalTokens(byte[] secret, String audience, int minutes) {
        if (secret == null || secret.length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException(
                    "The token secret must be at least " + MIN_SECRET_BYTES + " bytes for HS512.");
        }
        if (!STAFF.equals(audience) && !PLAYERS.equals(audience)) {
            throw new IllegalArgumentException("Unknown token audience " + audience);
        }
        if (minutes < 1) {
            throw new IllegalArgumentException("Tokens must be valid for at least a minute.");
        }
        this.audience = audience;
        this.minutes = minutes;
        key = new HmacKey(secret.clone());
        consumer = new JwtConsumerBuilder()
                .setJwsAlgorithmConstraints(
                        new AlgorithmConstraints(ConstraintType.PERMIT, AlgorithmIdentifiers.HMAC_SHA512))
                .setVerificationKey(key)
                .setExpectedIssuer(ISSUER).setExpectedAudience(audience)
                .setRequireExpirationTime().setRequireSubject().build();
    }

    public String audience() {
        return audience;
    }

    /** How long a token is valid. */
    public int minutes() {
        return minutes;
    }

    public String issue(String subject, int version) {
        JwtClaims claims = new JwtClaims();
        claims.setIssuer(ISSUER);
        claims.setAudience(audience);
        claims.setSubject(subject);
        claims.setClaim("ver", version);
        claims.setIssuedAtToNow();
        claims.setExpirationTimeMinutesInTheFuture(minutes);
        JsonWebSignature signature = new JsonWebSignature();
        signature.setAlgorithmHeaderValue(AlgorithmIdentifiers.HMAC_SHA512);
        signature.setKey(key);
        signature.setPayload(claims.toJson());
        try {
            return signature.getCompactSerialization();
        } catch (JoseException e) {
            throw new IllegalStateException("Cannot sign a token", e);
        }
    }

    @Override
    public Optional<Identity> verify(String token) {
        try {
            JwtClaims claims = consumer.processToClaims(token);
            Long version = claims.getClaimValue("ver", Long.class);
            return Optional.of(new Identity(claims.getSubject(), version == null ? 0 : version.intValue(), null));
        } catch (InvalidJwtException | MalformedClaimException e) {
            return Optional.empty();
        }
    }
}
