package com.hilthongames.towerdefense.backend.modules.staff;

import com.hilthongames.towerdefense.backend.common.Module;
import com.hilthongames.towerdefense.backend.common.auth.Caller;
import com.hilthongames.towerdefense.backend.common.auth.LocalTokens;
import com.hilthongames.towerdefense.backend.common.auth.PasswordHasher;
import com.hilthongames.towerdefense.backend.common.auth.Tokens;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.web.Router;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

/**
 * The people who run the games: accounts, roles and sign-in. With OpenID
 * Connect the identity provider checks the password, but only people who have
 * an account here get in. This class only wires the parts together.
 */
public final class StaffModule implements Module {
    static final String SCHEMA = "staff";

    private final StaffSessions sessions;
    private final StaffEndpoints endpoints;

    /** @param tokens our own staff tokens, or those of an identity provider */
    public StaffModule(Db db, Clock clock, PasswordHasher hasher, Tokens tokens) {
        if (tokens instanceof LocalTokens local && !LocalTokens.STAFF.equals(local.audience())) {
            throw new IllegalArgumentException("Staff need tokens for the audience " + LocalTokens.STAFF);
        }
        StaffStore store = new StaffStore(db);
        sessions = new StaffSessions(store, tokens);
        endpoints = new StaffEndpoints(new StaffAccounts(clock, hasher, store, sessions), store, sessions);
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
     * The active staff member behind a token, with the permissions the role has
     * now.
     */
    public Optional<Caller> callerFor(String token) {
        return sessions.callerFor(token);
    }
}
