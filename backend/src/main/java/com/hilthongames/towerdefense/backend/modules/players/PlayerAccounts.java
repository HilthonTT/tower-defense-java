package com.hilthongames.towerdefense.backend.modules.players;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Ids;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.auth.PasswordHasher;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.events.EventBus;
import com.hilthongames.towerdefense.backend.modules.players.contracts.PlayerRegistered;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

/** Registration, sign-in and account changes. Callers validate the input first. */
final class PlayerAccounts {
    private final Db db;
    private final EventBus bus;
    private final Clock clock;
    private final PasswordHasher hasher;
    private final PlayerStore store;
    private final PlayerSessions sessions;

    PlayerAccounts(Db db, EventBus bus, Clock clock, PasswordHasher hasher, PlayerStore store,
            PlayerSessions sessions) {
        this.db = db;
        this.bus = bus;
        this.clock = clock;
        this.hasher = hasher;
        this.store = store;
        this.sessions = sessions;
    }

    Result<Player> get(UUID playerId) {
        return Result.of(store.byId(playerId), () -> ApiError.notFound("The player")).map(PlayerAccount::player);
    }

    Result<Session> register(String username, String password) {
        String hash = hasher.hash(password);
        return db.tx(tx -> {
            Optional<PlayerAccount> created = store.insert(tx, Ids.next(), username, hash, clock.instant());
            if (created.isPresent()) {
                bus.publish(tx, PlayersModule.SCHEMA, new PlayerRegistered(created.get().player().id(), username));
            }
            return Result.of(created, () -> ApiError.conflict("username_taken", "This name is already taken."));
        }).map(sessions::open);
    }

    /**
     * Checks a password even when there is no such player, so the time taken does
     * not reveal which names exist.
     */
    Result<Session> login(String username, String password) {
        Optional<PlayerAccount> found = PlayerRules.isUsername(username) ? store.byUsername(username)
                : Optional.empty();
        boolean correct = hasher.verify(PlayerRules.forVerify(password),
                found.map(PlayerAccount::passwordHash).orElse(null));
        return Result.of(found.filter(account -> correct),
                () -> ApiError.of(401, "wrong_login", "The name or password is wrong."))
                .flatMap(account -> account.player().active() ? Result.ok(account)
                        : Result.fail(ApiError.of(403, "blocked", "This account is blocked.")))
                .flatMap(account -> Result.of(store.recordLogin(account.player().id(), clock.instant()),
                        () -> ApiError.notFound("The player")))
                .map(sessions::open);
    }

    /** Also signs the player out everywhere, so the answer holds a new session. */
    Result<Session> changePassword(UUID playerId, String currentPassword, String newPassword) {
        return Result.of(store.byId(playerId)
                .filter(account -> hasher.verify(PlayerRules.forVerify(currentPassword), account.passwordHash())),
                () -> ApiError.invalid("The current password is wrong."))
                .flatMap(account -> Result.of(
                        store.changePassword(playerId, account.tokenVersion(), hasher.hash(newPassword)),
                        () -> ApiError.conflict("changed", "The account changed meanwhile; try again.")))
                .map(changed -> {
                    sessions.forget(playerId);
                    return sessions.open(changed);
                });
    }

    Result<Player> setActive(UUID playerId, boolean active) {
        Optional<PlayerAccount> changed = store.setActive(playerId, active);
        sessions.forget(playerId);
        return Result.of(changed, () -> ApiError.notFound("The player")).map(PlayerAccount::player);
    }
}
