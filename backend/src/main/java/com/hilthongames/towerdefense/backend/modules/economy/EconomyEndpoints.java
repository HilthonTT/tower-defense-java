package com.hilthongames.towerdefense.backend.modules.economy;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Money;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.Validation;
import com.hilthongames.towerdefense.backend.common.auth.Permission;
import com.hilthongames.towerdefense.backend.common.web.Request;
import com.hilthongames.towerdefense.backend.common.web.Response;
import com.hilthongames.towerdefense.backend.common.web.Router;
import com.hilthongames.towerdefense.rules.TowerType;

/** The HTTP side of the economy module: reads and checks requests, then hands over. */
final class EconomyEndpoints {
    private static final long MAX_AMOUNT = 1_000_000_000L;

    record SaveOffer(String currency, Long price, Boolean active) {
    }

    record Grant(String currency, Long amount, String reason, String reference) {
    }

    private final Shop shop;
    private final ShopStore store;
    private final Rewards rewards;
    private final WalletStore wallets;

    EconomyEndpoints(Shop shop, ShopStore store, Rewards rewards, WalletStore wallets) {
        this.shop = shop;
        this.store = store;
        this.rewards = rewards;
        this.wallets = wallets;
    }

    void routes(Router router) {
        router.open("GET", "/v1/shop", r -> Result.ok(Response.ok(store.activeOffers())));
        router.player("GET", "/v1/me/wallet", r -> Result.ok(Response.ok(wallets.balances(r.playerId()))));
        router.player("GET", "/v1/me/ledger", r -> r.queryInt("limit", 50, 1, 200)
                .map(limit -> Response.ok(wallets.ledger(r.playerId(), limit))));
        router.player("GET", "/v1/me/towers", r -> Result.ok(Response.ok(shop.towersOf(r.playerId()))));
        router.player("POST", "/v1/me/towers/{tower}", r -> tower(r)
                .flatMap(tower -> shop.unlock(r.playerId(), tower)).map(Response::ok));
        router.admin(Permission.SHOP_MANAGE, "PUT", "/v1/admin/shop/{tower}", this::saveOffer);
        router.admin(Permission.PLAYERS_MANAGE, "POST", "/v1/admin/players/{player}/grants", this::grant);
    }

    private Result<Response> saveOffer(Request request) {
        return tower(request).flatMap(tower -> request.body(SaveOffer.class).flatMap(body -> {
            Validation check = new Validation();
            Currencies.check(check, "currency", body.currency());
            long price = check.range("price", body.price(), 0, MAX_AMOUNT);
            check.required("active", body.active());
            check.that(!tower.starter(), "tower", "is free for everyone.");
            return check.then(() -> Result.ok(
                    store.save(new Offer(tower, body.currency(), price, body.active())))).map(Response::ok);
        }));
    }

    private Result<Response> grant(Request request) {
        return request.pathId("player").flatMap(id -> request.body(Grant.class).flatMap(body -> {
            Validation check = new Validation();
            Currencies.check(check, "currency", body.currency());
            long amount = check.range("amount", body.amount(), 1, MAX_AMOUNT);
            String reason = check.text("reason", body.reason(), 100);
            String reference = check.text("reference", body.reference(), 128);
            return check.then(() -> rewards.grant(id, new Money(body.currency(), amount), reason, reference))
                    .map(Response::ok);
        }));
    }

    private static Result<TowerType> tower(Request request) {
        return Result.of(ShopStore.towerNamed(request.path("tower")), () -> ApiError.notFound("This tower"));
    }
}
