package com.hilthongames.towerdefense.backend.common.auth;

import java.util.Optional;

/**
 * Checks the tokens sent as {@code Authorization: Bearer}: our own
 * ({@link LocalTokens}) or an identity provider's ({@link OidcTokens}).
 */
public interface Tokens {
    /**
     * @param subject       the staff or player id for our own tokens, the provider's
     *                      user id for OpenID Connect
     * @param version       the account's token version; 0 for OpenID Connect
     * @param verifiedEmail only set when the identity provider confirmed the
     *                      address
     */
    record Identity(String subject, int version, String verifiedEmail) {
    }

    /** Empty when the token is expired, altered or meant for someone else. */
    Optional<Identity> verify(String token);
}
