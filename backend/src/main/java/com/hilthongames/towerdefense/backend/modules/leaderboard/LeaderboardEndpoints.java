package com.hilthongames.towerdefense.backend.modules.leaderboard;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.web.Request;
import com.hilthongames.towerdefense.backend.common.web.Response;
import com.hilthongames.towerdefense.backend.common.web.Router;
import com.hilthongames.towerdefense.rules.GameMap;
import java.time.Clock;

/** The HTTP side of the leaderboards module: reads and checks requests, then hands over. */
final class LeaderboardEndpoints {
    private final LeaderboardStore store;
    private final Clock clock;

    LeaderboardEndpoints(LeaderboardStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    void routes(Router router) {
        router.open("GET", "/v1/leaderboards/{map}", this::top);
        router.player("GET", "/v1/leaderboards/{map}/me", this::myRank);
    }

    private Result<Response> top(Request request) {
        return map(request).flatMap(map -> period(request).flatMap(period -> request.queryInt("limit", 50, 1, 100)
                .map(limit -> Response.ok(new Board(map.id(), period, store.top(map, period, limit))))));
    }

    private Result<Response> myRank(Request request) {
        return map(request).flatMap(map -> period(request).flatMap(period -> Result.of(
                store.find(map, period, request.playerId()), () -> ApiError.notFound("A score for this player"))))
                .map(Response::ok);
    }

    private static Result<GameMap> map(Request request) {
        return Result.of(GameMap.byId(request.path("map")), () -> ApiError.notFound("The map"));
    }

    private Result<String> period(Request request) {
        return Periods.parse(request.query().get("period"), clock.instant());
    }
}
