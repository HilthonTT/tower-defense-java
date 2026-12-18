package com.hilthongames.towerdefense.backend;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.auth.Permission;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.events.EventBus;
import com.hilthongames.towerdefense.backend.common.web.Request;
import com.hilthongames.towerdefense.backend.common.web.Response;
import com.hilthongames.towerdefense.backend.common.web.Router;
import java.util.Map;

/** Endpoints about the backend itself: whether it works, and events that failed. */
final class SystemEndpoints {
    private final Db db;
    private final EventBus bus;

    SystemEndpoints(Db db, EventBus bus) {
        this.db = db;
        this.bus = bus;
    }

    void routes(Router router) {
        router.open("GET", "/health", r -> Result.ok(Response.ok(Map.of("status", "up"))));
        router.open("GET", "/ready", this::ready);
        router.admin(Permission.SYSTEM_READ, "GET", "/v1/admin/events", r -> Result.ok(Response.ok(bus.status())));
        router.admin(Permission.SYSTEM_READ, "GET", "/v1/admin/events/parked",
                r -> Result.ok(Response.ok(bus.parked())));
        router.admin(Permission.SYSTEM_MANAGE, "POST", "/v1/admin/events/{module}/{event}/retry",
                r -> r.pathId("event").flatMap(event -> bus.retry(r.path("module"), event))
                        .map(event -> Response.noContent()));
    }

    private Result<Response> ready(Request request) {
        try {
            db.tx(tx -> tx.one("SELECT 1", rs -> true));
            return Result.ok(Response.ok(Map.of("status", "ready")));
        } catch (Db.DbException e) {
            return Result.fail(ApiError.of(503, "not_ready", "The database cannot be reached."));
        }
    }
}
