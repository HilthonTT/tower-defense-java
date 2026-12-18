package com.hilthongames.towerdefense.backend.modules.economy;

import com.hilthongames.towerdefense.backend.common.Module;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.events.EventBus;
import com.hilthongames.towerdefense.backend.common.web.Router;
import com.hilthongames.towerdefense.backend.modules.economy.contracts.TowersApi;
import com.hilthongames.towerdefense.backend.modules.players.contracts.PlayerLeveledUp;
import com.hilthongames.towerdefense.backend.modules.players.contracts.PlayersApi;
import com.hilthongames.towerdefense.backend.modules.runs.contracts.RunFinished;
import com.hilthongames.towerdefense.rules.TowerType;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Coins, gems and the towers they unlock. This class only wires the parts together. */
public final class EconomyModule implements Module, TowersApi {
    static final String SCHEMA = "economy";

    private final Shop shop;
    private final Rewards rewards;
    private final EconomyEndpoints endpoints;

    public EconomyModule(Db db, PlayersApi players) {
        ShopStore store = new ShopStore(db);
        shop = new Shop(db, store);
        rewards = new Rewards(db, players);
        endpoints = new EconomyEndpoints(shop, store, rewards, new WalletStore(db));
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
        bus.subscribe(SCHEMA, "economy.run-reward", RunFinished.class, rewards::forRun);
        bus.subscribe(SCHEMA, "economy.level-reward", PlayerLeveledUp.class, rewards::forLevel);
    }

    @Override
    public Set<TowerType> towersOf(UUID playerId) {
        return shop.towersOf(playerId);
    }
}
