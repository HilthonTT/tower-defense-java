package com.hilthongames.towerdefense.backend.common.auth;

import java.util.Optional;
import org.jose4j.jwa.AlgorithmConstraints;
import org.jose4j.jwa.AlgorithmConstraints.ConstraintType;
import org.jose4j.jwk.HttpsJwks;
import org.jose4j.jws.AlgorithmIdentifiers;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.jwt.MalformedClaimException;
import org.jose4j.jwt.consumer.InvalidJwtException;
import org.jose4j.jwt.consumer.JwtConsumer;
import org.jose4j.jwt.consumer.JwtConsumerBuilder;
import org.jose4j.keys.resolvers.HttpsJwksVerificationKeyResolver;
import org.jose4j.lang.UnresolvableKeyException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tokens from an OpenID Connect provider such as Entra ID, Auth0 or Keycloak.
 * Its keys are fetched and cached.
 */
public final class OidcTokens implements Tokens {
    private static final Logger LOG = LoggerFactory.getLogger(OidcTokens.class);

    private final JwtConsumer consumer;

    public OidcTokens(String issuer, String audience, String jwksUrl) {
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
