package com.hilthongames.towerdefense.backend.modules.players;

import com.hilthongames.towerdefense.backend.common.auth.LocalTokens;
import com.hilthongames.towerdefense.backend.common.auth.TtlCache;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/** Issues player tokens and checks them on every request. */
final class PlayerSessions {
    private final PlayerStore store;
    private final LocalTokens tokens;
    /**
     * Saves a query per request. Blocking a player or changing a password on another
     * copy of the backend counts within 30 seconds.
     */
    private final TtlCache<UUID, PlayerAccount> cache = new TtlCache<>(Duration.ofSeconds(30));

    PlayerSessions(PlayerStore store, LocalTokens tokens) {
        this.store = store;
        this.tokens = tokens;
    }

    Session open(PlayerAccount account) {
        return new Session(tokens.issue(account.player().id().toString(), account.tokenVersion()),
                LocalTokens.MINUTES, account.player());
    }

    /**
     * The player behind a token, unless it expired or the player was blocked or
     * signed out.
     */
    Optional<UUID> playerFor(String token) {
        return tokens.verify(token).flatMap(identity -> parse(identity.subject()).flatMap(id -> {
            Optional<PlayerAccount> account = cache.get(id);
            if (account.isEmpty()) {
                account = store.byId(id);
                account.ifPresent(found -> cache.put(id, found));
            }
            return account.filter(a -> a.tokenVersion() == identity.version() && a.player().active()).map(a -> id);
        }));
    }

    /** Call after a change that may end the player's sessions. */
    void forget(UUID playerId) {
        cache.remove(playerId);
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
