package com.hilthongames.towerdefense.backend.modules.runs;

import com.hilthongames.towerdefense.backend.common.Module;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.events.EventBus;
import com.hilthongames.towerdefense.backend.common.web.Router;
import com.hilthongames.towerdefense.backend.modules.economy.contracts.TowersApi;
import java.time.Clock;
import java.util.List;

/** Starts games, checks their results and stores them. This class only wires the parts together. */
public final class RunsModule implements Module {
    static final String SCHEMA = "runs";

    private final Runs runs;
    private final RunEndpoints endpoints;

    public RunsModule(Db db, EventBus bus, Clock clock, TowersApi towers) {
        RunStore store = new RunStore(db);
        runs = new Runs(db, bus, clock, towers, store);
        endpoints = new RunEndpoints(runs, store);
    }

    @Override
    public String schema() {
        return SCHEMA;
    }

    @Override
    public List<String> migrations() {
        return List.of("V001__init");
    }

    @Override
    public void routes(Router router) {
        endpoints.routes(router);
    }

    /**
     * Closes games that were never finished, for example because the player's
     * computer went off. Returns how many.
     */
    public int abandonStale() {
        return runs.abandonStale();
    }
}
