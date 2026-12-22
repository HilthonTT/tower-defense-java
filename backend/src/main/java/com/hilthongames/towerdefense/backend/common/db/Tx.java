package com.hilthongames.towerdefense.backend.common.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One open transaction. Passing it as a parameter makes it visible which code
 * runs inside it.
 */
public final class Tx {
    private static final Logger LOG = LoggerFactory.getLogger(Tx.class);

    @FunctionalInterface
    public interface Mapper<T> {
        T map(final ResultSet rs) throws SQLException;
    }

    private final Connection connection;
    private final List<Runnable> afterCommit = new ArrayList<>();

    Tx(final Connection connection) {
        this.connection = connection;
    }

    public int update(String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = prepare(sql, params)) {
            return statement.executeUpdate();
        }
    }

    public <T> List<T> list(String sql, Mapper<T> mapper, Object... params) throws SQLException {
        try (PreparedStatement statement = prepare(sql, params); ResultSet rs = statement.executeQuery()) {
            List<T> rows = new ArrayList<>();
            while (rs.next()) {
                rows.add(mapper.map(rs));
            }
            return rows;
        }
    }

    public <T> Optional<T> one(String sql, Mapper<T> mapper, Object... params) throws SQLException {
        return list(sql, mapper, params).stream().findFirst();
    }

    /** Runs a whole script; only for migrations. */
    void script(String sql) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    /** Waits until no other transaction holds the lock with this name, and keeps it until this one ends. */
    public void lock(String name) throws SQLException {
        list("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", rs -> true, name);
    }

    public void afterCommit(final Runnable action) {
        afterCommit.add(action);
    }

    /**
     * The transaction is already committed here, so a failing action must not make
     * the caller believe it was not, nor stop the actions after it.
     */
    void runAfterCommit() {
        for (Runnable action : afterCommit) {
            try {
                action.run();
            } catch (RuntimeException e) {
                LOG.warn("An action after a commit failed; the commit stands.", e);
            }
        }
    }

    public static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    public static UUID uuid(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, UUID.class);
    }

    private PreparedStatement prepare(String sql, Object... params) throws SQLException {
        final PreparedStatement statement = connection.prepareStatement(sql);

        try {
            for (int i = 0; i < params.length; i++) {
                Object value = params[i];
                if (value instanceof Instant instant) {
                    value = instant.atOffset(ZoneOffset.UTC);
                } else if (value instanceof String[] texts) {
                    value = connection.createArrayOf("text", texts);
                } else if (value instanceof UUID[] ids) {
                    value = connection.createArrayOf("uuid", ids);
                }
                statement.setObject(i + 1, value);
            }
            return statement;
        } catch (SQLException e) {
            statement.close();
            throw e;
        }
    }
}
