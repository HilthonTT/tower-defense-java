package com.hilthongames.towerdefense.backend.modules.players;

import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.Validation;
import com.hilthongames.towerdefense.backend.common.auth.Permission;
import com.hilthongames.towerdefense.backend.common.web.Request;
import com.hilthongames.towerdefense.backend.common.web.Response;
import com.hilthongames.towerdefense.backend.common.web.Router;

/** The HTTP side of the players module: reads and checks requests, then hands over. */
final class PlayerEndpoints {
    record Credentials(String username, String password) {
    }

    record ChangePassword(String currentPassword, String newPassword) {
    }

    record SetActive(Boolean active) {
    }

    private final PlayerAccounts accounts;
    private final PlayerStore store;

    PlayerEndpoints(PlayerAccounts accounts, PlayerStore store) {
        this.accounts = accounts;
        this.store = store;
    }

    void routes(Router router) {
        router.openLimited("POST", "/v1/players/register", this::register);
        router.openLimited("POST", "/v1/players/login", this::login);
        router.player("GET", "/v1/me", r -> accounts.get(r.playerId()).map(Response::ok));
        router.player("POST", "/v1/me/password", this::changePassword);
        router.admin(Permission.GAMES_READ, "GET", "/v1/admin/players", this::search);
        router.admin(Permission.GAMES_MANAGE, "PUT", "/v1/admin/players/{player}/active", this::setActive);
    }

    private Result<Response> register(Request request) {
        return request.body(Credentials.class).flatMap(body -> {
            Validation check = new Validation();
            PlayerRules.checkUsername(check, "username", body.username());
            PlayerRules.PASSWORD.check(check, "password", body.password());
            return check.then(() -> accounts.register(body.username(), body.password()))
                    .map(Response::created);
        });
    }

    /** No validation errors here: they would tell which names fit the rules. */
    private Result<Response> login(Request request) {
        return request.body(Credentials.class)
                .flatMap(body -> accounts.login(body.username(), body.password()))
                .map(Response::ok);
    }

    private Result<Response> changePassword(Request request) {
        return request.body(ChangePassword.class).flatMap(body -> {
            Validation check = new Validation();
            check.required("currentPassword", body.currentPassword());
            PlayerRules.PASSWORD.check(check, "newPassword", body.newPassword());
            return check.then(() -> accounts.changePassword(request.playerId(), body.currentPassword(),
                    body.newPassword())).map(Response::ok);
        });
    }

    private Result<Response> search(Request request) {
        return request.search().flatMap(username -> request.paging()
                .map(paging -> Response.ok(store.search(username, paging))));
    }

    private Result<Response> setActive(Request request) {
        return request.pathId("player").flatMap(id -> request.body(SetActive.class).flatMap(body -> {
            Validation check = new Validation();
            check.required("active", body.active());
            return check.then(() -> accounts.setActive(id, body.active())).map(Response::ok);
        }));
    }
}
