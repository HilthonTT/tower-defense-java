package com.hilthongames.towerdefense.backend.modules.runs;

import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.Validation;
import com.hilthongames.towerdefense.backend.common.web.Request;
import com.hilthongames.towerdefense.backend.common.web.Response;
import com.hilthongames.towerdefense.backend.common.web.Router;
import com.hilthongames.towerdefense.rules.Action;
import com.hilthongames.towerdefense.rules.Game;
import com.hilthongames.towerdefense.rules.GameMap;
import com.hilthongames.towerdefense.rules.Replay;
import java.util.List;
import java.util.Optional;

/** The HTTP side of the runs module: reads and checks requests, then hands over. */
final class RunEndpoints {
    /** @param rulesVersion what the player's game was built with */
    record Start(String map, Integer rulesVersion) {
    }

    /** @param ticks how long the game went on, also when it was given up */
    record Finish(Integer ticks, List<Action> actions) {
    }

    private final Runs runs;
    private final RunStore store;

    RunEndpoints(Runs runs, RunStore store) {
        this.runs = runs;
        this.store = store;
    }

    void routes(Router router) {
        router.player("POST", "/v1/runs", this::start);
        router.player("GET", "/v1/runs/{run}", this::get);
        router.player("POST", "/v1/runs/{run}/finish", this::finish);
        router.player("GET", "/v1/me/runs", r -> r.paging()
                .map(paging -> Response.ok(store.history(r.playerId(), paging))));
        router.player("GET", "/v1/me/maps", r -> Result.ok(Response.ok(store.best(r.playerId()))));
    }

    private Result<Response> start(Request request) {
        return request.body(Start.class).flatMap(body -> {
            Optional<GameMap> map = GameMap.byId(body.map());
            Validation check = new Validation();
            check.that(map.isPresent(), "map", "must be one of " + String.join(", ", RunStore.MAPS) + ".");
            check.required("rulesVersion", body.rulesVersion());
            return check.then(() -> runs.start(request.playerId(), map.orElseThrow(), body.rulesVersion()))
                    .map(run -> Response.created(run.view()));
        });
    }

    private Result<Response> get(Request request) {
        return request.pathId("run").flatMap(id -> runs.get(request.playerId(), id))
                .map(run -> Response.ok(run.view()));
    }

    private Result<Response> finish(Request request) {
        return request.pathId("run").flatMap(id -> request.body(Finish.class).flatMap(body -> {
            Validation check = new Validation();
            int ticks = (int) check.range("ticks", body.ticks(), 0, Game.MAX_TICKS);
            check.required("actions", body.actions());
            check.that(body.actions() == null || body.actions().size() <= Replay.MAX_ACTIONS, "actions",
                    "must hold at most " + Replay.MAX_ACTIONS + " actions.");
            return check.then(() -> runs.finish(request.playerId(), id, body.actions(), ticks))
                    .map(run -> Response.ok(run.view()));
        }));
    }
}
