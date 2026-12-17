package com.hilthongames.towerdefense.backend.common.web;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.auth.Caller;
import com.sun.net.httpserver.HttpExchange;
import java.util.Optional;
import java.util.UUID;

/** Decides who is calling and whether they may use a route. */
final class Gatekeeper {
    /** Who is calling: a player, staff, or nobody in particular. */
    record Identity(UUID playerId, Caller caller) {
        static final Identity NOBODY = new Identity(null, null);
    }

    private final Authenticator authenticator;
    private final TrustedProxies proxies;
    private final RateLimiter loginLimiter;

    Gatekeeper(Authenticator authenticator, TrustedProxies proxies, RateLimiter loginLimiter) {
        this.authenticator = authenticator;
        this.proxies = proxies;
        this.loginLimiter = loginLimiter;
    }

    Result<Identity> identify(HttpExchange exchange, Router.Access access) {
        return switch (access) {
            case Router.Open open -> open.limited() ? limit(exchange) : Result.ok(Identity.NOBODY);
            case Router.Player player -> Result.of(
                    Optional.ofNullable(bearer(exchange)).flatMap(authenticator::playerFor)
                            .map(playerId -> new Identity(playerId, null)),
                    () -> unauthorized("Sign in first."));
            case Router.Admin admin -> Result.of(
                    authenticator.callerFor(apiKey(exchange), bearer(exchange)),
                    () -> unauthorized("Sign in as staff, or send the admin key."))
                    .flatMap(caller -> admin.permission() == null
                            || caller.permissions().contains(admin.permission())
                                    ? Result.ok(new Identity(null, caller))
                                    : Result.fail(ApiError.of(403, "forbidden",
                                            "This needs the permission " + admin.permission() + ".")));
        };
    }

    /** Counts calls per client address, for sign-in. */
    private Result<Identity> limit(HttpExchange exchange) {
        String client = proxies.clientIp(exchange.getRemoteAddress().getAddress(),
                exchange.getRequestHeaders().get("X-Forwarded-For"));
        long wait = loginLimiter.secondsToWait(client);
        if (wait == 0) {
            return Result.ok(Identity.NOBODY);
        }
        exchange.getResponseHeaders().set("Retry-After", Long.toString(wait));
        return Result.fail(ApiError.of(429, "too_many_attempts",
                "Too many attempts. Try again in " + wait + " seconds."));
    }

    private static String apiKey(HttpExchange exchange) {
        return exchange.getRequestHeaders().getFirst("X-Api-Key");
    }

    private static String bearer(HttpExchange exchange) {
        String header = exchange.getRequestHeaders().getFirst("Authorization");
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        String token = header.substring(7).strip();
        return token.isEmpty() ? null : token;
    }

    private static ApiError unauthorized(String message) {
        return ApiError.of(401, "unauthorized", message);
    }
}
