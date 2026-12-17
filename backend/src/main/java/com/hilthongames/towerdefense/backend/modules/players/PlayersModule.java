package com.hilthongames.towerdefense.backend.modules.players;

import com.hilthongames.towerdefense.backend.common.Module;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.auth.PasswordHasher;
import com.hilthongames.towerdefense.backend.common.auth.LocalTokens;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.events.EventBus;
import com.hilthongames.towerdefense.backend.common.web.Router;
import com.hilthongames.towerdefense.backend.modules.players.contracts.PlayersApi;
import com.hilthongames.towerdefense.backend.modules.runs.contracts.RunFinished;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Player accounts, sign-in, experience and levels. This class only wires the parts together. */
public final class PlayersModule implements Module, PlayersApi {
    static final String SCHEMA = "players";

    private final PlayerSessions sessions;
    private final PlayerAccounts accounts;
    private final PlayerEndpoints endpoints;
    private final XpAwards xpAwards;

    public PlayersModule(Db db, EventBus bus, Clock clock, PasswordHasher hasher, LocalTokens tokens) {
        if (!LocalTokens.PLAYERS.equals(tokens.audience())) {
            throw new IllegalArgumentException("Players need tokens for the audience " + LocalTokens.PLAYERS);
        }
        PlayerStore store = new PlayerStore(db);
        sessions = new PlayerSessions(store, tokens);
        accounts = new PlayerAccounts(db, bus, clock, hasher, store, sessions);
        endpoints = new PlayerEndpoints(accounts, store);
        xpAwards = new XpAwards(bus, store);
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
        bus.subscribe(SCHEMA, "players.award-xp", RunFinished.class, xpAwards);
    }

    /**
     * The player behind a token, unless it expired or the player was blocked or
     * signed out.
     */
    public Optional<UUID> playerFor(String token) {
        return sessions.playerFor(token);
    }

    @Override
    public Result<UUID> findPlayer(UUID playerId) {
        return accounts.get(playerId).map(Player::id);
    }
}
