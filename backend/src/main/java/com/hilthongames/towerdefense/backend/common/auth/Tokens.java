package com.hilthongames.towerdefense.backend.common.auth;

import java.util.Optional;
import org.jose4j.jwa.AlgorithmConstraints;
import org.jose4j.jwa.AlgorithmConstraints.ConstraintType;
import org.jose4j.jwk.HttpsJwks;
import org.jose4j.jws.AlgorithmIdentifiers;
import org.jose4j.jws.JsonWebSignature;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.jwt.MalformedClaimException;
import org.jose4j.jwt.consumer.InvalidJwtException;
import org.jose4j.jwt.consumer.JwtConsumer;
import org.jose4j.jwt.consumer.JwtConsumerBuilder;
import org.jose4j.keys.HmacKey;
import org.jose4j.keys.resolvers.HttpsJwksVerificationKeyResolver;
import org.jose4j.lang.JoseException;
import org.jose4j.lang.UnresolvableKeyException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Signs and checks the tokens that staff send as {@code Authorization: Bearer}.
 */
public interface Tokens {
    /**
     * @param subject       the staff id for our own tokens, the provider's user id
     *                      for OpenID Connect
     * @param version       the account's token version; 0 for OpenID Connect
     * @param verifiedEmail only set when the identity provider confirmed the
     *                      address
     */
    record Identity(String subject, int version, String verifiedEmail) {
    }

    /** Empty when the token is expired, altered or meant for someone else. */
    Optional<Identity> verify(String token);

    /** Tokens this backend issues after a password sign-in, signed with HS512. */
    final class Local implements Tokens {
        public static final int MINUTES = 60;
        private static final String ISSUER = "game-backend";
        private static final String AUDIENCE = "game-backend-staff";

        private final HmacKey key;
        private final JwtConsumer consumer;

        /** HS512 needs a key of at least 512 bits. */
        public static final int MIN_SECRET_BYTES = 64;

        public Local(byte[] secret) {
            if (secret == null || secret.length < MIN_SECRET_BYTES) {
                throw new IllegalArgumentException(
                        "The token secret must be at least " + MIN_SECRET_BYTES + " bytes for HS512.");
            }
            key = new HmacKey(secret.clone());
            consumer = new JwtConsumerBuilder()
                    .setJwsAlgorithmConstraints(
                            new AlgorithmConstraints(ConstraintType.PERMIT, AlgorithmIdentifiers.HMAC_SHA512))
                    .setVerificationKey(key)
                    .setExpectedIssuer(ISSUER).setExpectedAudience(AUDIENCE)
                    .setRequireExpirationTime().setRequireSubject().build();
        }

        public String issue(String subject, int version) {
            JwtClaims claims = new JwtClaims();
            claims.setIssuer(ISSUER);
            claims.setAudience(AUDIENCE);
            claims.setSubject(subject);
            claims.setClaim("ver", version);
            claims.setIssuedAtToNow();
            claims.setExpirationTimeMinutesInTheFuture(MINUTES);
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

    /**
     * Tokens from an OpenID Connect provider such as Entra ID, Auth0 or Keycloak.
     * Its keys are fetched and cached.
     */
    final class Oidc implements Tokens {
        private static final Logger LOG = LoggerFactory.getLogger(Oidc.class);

        private final JwtConsumer consumer;

        public Oidc(String issuer, String audience, String jwksUrl) {
            consumer = new JwtConsumerBuilder()
                    .setJwsAlgorithmConstraints(new AlgorithmConstraints(ConstraintType.PERMIT,
                            AlgorithmIdentifiers.RSA_USING_SHA256, AlgorithmIdentifiers.RSA_USING_SHA384,
                            AlgorithmIdentifiers.RSA_USING_SHA512, AlgorithmIdentifiers.RSA_PSS_USING_SHA256,
                            AlgorithmIdentifiers.ECDSA_USING_P256_CURVE_AND_SHA256,
                            AlgorithmIdentifiers.ECDSA_USING_P384_CURVE_AND_SHA384))
                    .setVerificationKeyResolver(new HttpsJwksVerificationKeyResolver(new HttpsJwks(jwksUrl)))
                    .setExpectedIssuer(issuer).setExpectedAudience(audience)
                    .setRequireExpirationTime().setRequireSubject().setAllowedClockSkewInSeconds(30).build();
        }

        @Override
        public Optional<Identity> verify(String token) {
            try {
                JwtClaims claims = consumer.processToClaims(token);
                // Some providers send email_verified as the string "true".
                Object emailVerified = claims.getClaimValue("email_verified");
                boolean verified = Boolean.TRUE.equals(emailVerified) || "true".equals(emailVerified);
                return Optional.of(new Identity(claims.getSubject(), 0,
                        verified ? claims.getStringClaimValue("email") : null));
            } catch (InvalidJwtException e) {
                if (e.getCause() instanceof UnresolvableKeyException) {
                    LOG.warn("No matching key from the identity provider: {}", e.getCause().getMessage());
                }
                return Optional.empty();
            } catch (MalformedClaimException e) {
                return Optional.empty();
            }
        }
    }
}
