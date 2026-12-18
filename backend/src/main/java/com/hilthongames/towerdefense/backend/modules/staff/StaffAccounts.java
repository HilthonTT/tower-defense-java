package com.hilthongames.towerdefense.backend.modules.staff;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Ids;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.auth.PasswordHasher;
import com.hilthongames.towerdefense.backend.common.auth.PasswordRule;
import java.time.Clock;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Sign-in and account changes. Callers validate the input first. */
final class StaffAccounts {
    static final PasswordRule PASSWORD = new PasswordRule(12);

    private final Clock clock;
    private final PasswordHasher hasher;
    private final StaffStore store;
    private final StaffSessions sessions;

    StaffAccounts(Clock clock, PasswordHasher hasher, StaffStore store, StaffSessions sessions) {
        this.clock = clock;
        this.hasher = hasher;
        this.store = store;
        this.sessions = sessions;
    }

    /**
     * One answer for every cause, and a password check even when there is no such
     * account, so nobody can find out which accounts exist.
     */
    Result<Session> login(String email, String password) {
        Optional<StoredAccount> found = email == null || email.chars().anyMatch(Character::isISOControl)
                ? Optional.empty()
                : store.byEmail(email.strip().toLowerCase(Locale.ROOT));
        boolean correct = hasher.verify(password,
                found.map(StoredAccount::passwordHash).orElse(null));
        return Result.of(found.filter(stored -> correct && stored.account().active()),
                () -> ApiError.of(401, "wrong_login", "The email address or password is wrong."))
                .flatMap(sessions::open);
    }

    /**
     * @param password    null with OpenID Connect
     * @param oidcSubject null when the first sign-in should link the account
     */
    Result<Account> create(String email, String name, Role role, String password, String oidcSubject) {
        String hash = password == null ? null : hasher.hash(password);
        Account account = new Account(Ids.next(), email, name, role, true, clock.instant());
        return Result.of(store.insert(account, hash, oidcSubject),
                () -> ApiError.conflict("account_exists", "This person already has an account."));
    }

    Result<Account> change(UUID id, String name, Role role, boolean active) {
        Optional<Account> changed = store.change(id, name, role, active);
        sessions.forget(id);
        return Result.of(changed, StaffAccounts::notFound);
    }

    /** For someone who forgot theirs. Also signs the person out everywhere. */
    Result<Account> setPassword(UUID id, String password) {
        Optional<Account> changed = store.setPassword(id, hasher.hash(password));
        sessions.forget(id);
        return Result.of(changed, StaffAccounts::notFound);
    }

    /** Also signs the person out everywhere. */
    Result<Account> changeMyPassword(UUID id, String currentPassword, String newPassword) {
        return Result.of(store.byId(id), StaffAccounts::notFound)
                .flatMap(me -> hasher.verify(currentPassword, me.passwordHash())
                        ? Result.ok(me)
                        : Result.fail(ApiError.invalid("The current password is wrong.")))
                .flatMap(me -> {
                    Optional<Account> changed = store.changePassword(id, me.tokenVersion(), hasher.hash(newPassword));
                    sessions.forget(id);
                    return Result.of(changed,
                            () -> ApiError.conflict("changed", "The account changed meanwhile; try again."));
                });
    }

    private static ApiError notFound() {
        return ApiError.notFound("The account");
    }
}
