package com.hilthongames.towerdefense.backend.modules.leaderboard;

import com.hilthongames.towerdefense.backend.common.Module;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.events.EventBus;
import com.hilthongames.towerdefense.backend.common.web.Router;
import com.hilthongames.towerdefense.backend.modules.players.contracts.PlayerRegistered;
import com.hilthongames.towerdefense.backend.modules.runs.contracts.RunFinished;
import java.time.Clock;
import java.util.List;

/** The best scores per map, of all time and per week. This class only wires the parts together. */
public final class LeaderboardsModule implements Module {
    static final String SCHEMA = "leaderboards";

    private final LeaderboardUpdates updates;
    private final LeaderboardEndpoints endpoints;

    public LeaderboardsModule(Db db, Clock clock) {
        LeaderboardStore store = new LeaderboardStore(db);
        updates = new LeaderboardUpdates(store);
        endpoints = new LeaderboardEndpoints(store, clock);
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

    @Override
    public void subscriptions(EventBus bus) {
        bus.subscribe(SCHEMA, "leaderboards.record-run", RunFinished.class, updates::recordRun);
        bus.subscribe(SCHEMA, "leaderboards.player-name", PlayerRegistered.class, updates::saveName);
    }
}
