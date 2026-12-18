package com.hilthongames.towerdefense.backend.modules.staff;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.auth.Caller;
import com.hilthongames.towerdefense.backend.common.auth.LocalTokens;
import com.hilthongames.towerdefense.backend.common.auth.Tokens;
import com.hilthongames.towerdefense.backend.common.auth.TtlCache;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Issues staff tokens, or accepts an identity provider's, and checks them on every request. */
final class StaffSessions {
    private final StaffStore store;
    private final Tokens tokens;
    /** Null when staff sign in through an identity provider. */
    private final LocalTokens local;
    /**
     * Saves a query per request. A change made by another copy of the backend
     * counts within 30 seconds.
     */
    private final TtlCache<UUID, StoredAccount> cache = new TtlCache<>(Duration.ofSeconds(30));

    StaffSessions(StaffStore store, Tokens tokens) {
        this.store = store;
        this.tokens = tokens;
        this.local = tokens instanceof LocalTokens own ? own : null;
    }

    boolean usesPasswords() {
        return local != null;
    }

    /** Fails when staff sign in through an identity provider; otherwise what signs our own tokens. */
    Result<LocalTokens> requirePasswords() {
        return Result.of(Optional.ofNullable(local),
                () -> ApiError.conflict("passwords_disabled", "Sign in through the identity provider instead."));
    }

    Result<Session> open(StoredAccount stored) {
        Account account = stored.account();
        return requirePasswords().map(signer -> new Session(
                signer.issue(account.id().toString(), stored.tokenVersion()), LocalTokens.MINUTES, account,
                account.role().permissions()));
    }

    /**
     * The active staff member behind a token, with the permissions the role has
     * now.
     */
    Optional<Caller> callerFor(String token) {
        return tokens.verify(token)
                .flatMap(identity -> usesPasswords() ? localAccount(identity) : oidcAccount(identity))
                .map(StoredAccount::account)
                .filter(Account::active)
                .map(a -> new Caller(a.id(), a.email(), a.role().permissions()));
    }

    /** Call after a change to an account, so it counts at once. */
    void forget(UUID id) {
        cache.remove(id);
    }

    private Optional<StoredAccount> localAccount(Tokens.Identity identity) {
        return parse(identity.subject()).flatMap(id -> {
            Optional<StoredAccount> stored = cache.get(id);
            if (stored.isEmpty()) {
                stored = store.byId(id);
                stored.ifPresent(found -> cache.put(id, found));
            }
            return stored.filter(found -> found.tokenVersion() == identity.version());
        });
    }

    /**
     * The first sign-in links the account to the provider's id, so a later change
     * of email address is harmless.
     */
    private Optional<StoredAccount> oidcAccount(Tokens.Identity identity) {
        Optional<StoredAccount> known = store.byOidcSubject(identity.subject());
        if (known.isPresent() || identity.verifiedEmail() == null) {
            return known;
        }
        return store.linkOidcSubject(identity.verifiedEmail().toLowerCase(Locale.ROOT), identity.subject())
                // Another request of the same person may have linked it just now.
                .or(() -> store.byOidcSubject(identity.subject()));
    }

    /** Only this backend signs these tokens, but a broken subject must not become a 500. */
    private static Optional<UUID> parse(String subject) {
        try {
            return Optional.of(UUID.fromString(subject));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
