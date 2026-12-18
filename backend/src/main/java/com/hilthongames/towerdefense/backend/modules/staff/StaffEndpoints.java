package com.hilthongames.towerdefense.backend.modules.staff;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.Validation;
import com.hilthongames.towerdefense.backend.common.auth.Permission;
import com.hilthongames.towerdefense.backend.common.web.Request;
import com.hilthongames.towerdefense.backend.common.web.Response;
import com.hilthongames.towerdefense.backend.common.web.Router;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

/** The HTTP side of the staff module: reads and checks requests, then hands over. */
final class StaffEndpoints {
    record Login(String email, String password) {
    }

    /**
     * @param password    needed for password sign-in, not allowed with OpenID
     *                    Connect
     * @param oidcSubject the person's id at the provider; only needed when it does
     *                    not confirm email addresses
     */
    record Create(String email, String name, Role role, String password, String oidcSubject) {
    }

    record Change(String name, Role role, Boolean active) {
    }

    record SetPassword(String password) {
    }

    record ChangeMyPassword(String currentPassword, String newPassword) {
    }

    private final StaffAccounts accounts;
    private final StaffStore store;
    private final StaffSessions sessions;

    StaffEndpoints(StaffAccounts accounts, StaffStore store, StaffSessions sessions) {
        this.accounts = accounts;
        this.store = store;
        this.sessions = sessions;
    }

    void routes(Router router) {
        router.openLimited("POST", "/v1/staff/login", this::login);
        router.anyStaff("GET", "/v1/staff/me", r -> Result.ok(Response.ok(r.caller())));
        router.anyStaff("POST", "/v1/staff/me/password", this::changeMyPassword);
        router.admin(Permission.STAFF_MANAGE, "GET", "/v1/staff", this::search);
        router.admin(Permission.STAFF_MANAGE, "POST", "/v1/staff", this::create);
        router.admin(Permission.STAFF_MANAGE, "PUT", "/v1/staff/{account}", this::change);
        router.admin(Permission.STAFF_MANAGE, "POST", "/v1/staff/{account}/password", this::setPassword);
    }

    private Result<Response> login(Request request) {
        return sessions.requirePasswords().flatMap(signer -> request.body(Login.class))
                .flatMap(body -> accounts.login(body.email(), body.password()))
                .map(Response::ok);
    }

    private Result<Response> search(Request request) {
        return role(request).flatMap(role -> request.search().flatMap(text -> request.paging()
                .map(paging -> Response.ok(store.search(text, role, paging)))));
    }

    private static Result<Optional<Role>> role(Request request) {
        String name = request.query().get("role");
        Optional<Role> role = Arrays.stream(Role.values()).filter(r -> r.name().equals(name)).findFirst();
        return name == null || role.isPresent() ? Result.ok(role)
                : Result.fail(ApiError.invalid("role must be one of " + Arrays.toString(Role.values()) + "."));
    }

    private Result<Response> create(Request request) {
        return request.body(Create.class).flatMap(body -> {
            Validation check = new Validation();
            String email = check.email("email", body.email());
            String name = check.text("name", body.name(), 100);
            String subject = body.oidcSubject() == null ? null : check.text("oidcSubject", body.oidcSubject(), 255);
            check.required("role", body.role());
            if (sessions.usesPasswords()) {
                StaffAccounts.PASSWORD.check(check, "password", body.password());
            } else {
                check.that(body.password() == null, "password", "is not used with OpenID Connect.");
            }
            return check.then(() -> accounts.create(email, name, body.role(), body.password(), subject))
                    .map(Response::created);
        });
    }

    private Result<Response> change(Request request) {
        return request.pathId("account").flatMap(id -> request.body(Change.class).flatMap(body -> {
            Validation check = new Validation();
            String name = check.text("name", body.name(), 100);
            check.required("role", body.role());
            check.required("active", body.active());
            return check.then(() -> accounts.change(id, name, body.role(), body.active())).map(Response::ok);
        }));
    }

    private Result<Response> setPassword(Request request) {
        return sessions.requirePasswords().flatMap(signer -> request.pathId("account"))
                .flatMap(id -> request.body(SetPassword.class).flatMap(body -> {
                    Validation check = new Validation();
                    StaffAccounts.PASSWORD.check(check, "password", body.password());
                    return check.then(() -> accounts.setPassword(id, body.password()));
                })).map(done -> Response.noContent());
    }

    private Result<Response> changeMyPassword(Request request) {
        return sessions.requirePasswords().flatMap(signer -> request.body(ChangeMyPassword.class)).flatMap(body -> {
            UUID id = request.caller().staffId();
            if (id == null) {
                return Result.fail(ApiError.invalid("The admin key has no password."));
            }
            Validation check = new Validation();
            check.required("currentPassword", body.currentPassword());
            StaffAccounts.PASSWORD.check(check, "newPassword", body.newPassword());
            return check.then(() -> accounts.changeMyPassword(id, body.currentPassword(), body.newPassword()))
                    .map(done -> Response.noContent());
        });
    }
}
