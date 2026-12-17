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

/**
 * One open transaction. Passing it as a parameter makes it visible which code
 * runs inside it.
 */
public final class Tx {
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

    public void afterCommit(final Runnable action) {
        afterCommit.add(action);
    }

    void runAfterCommit() {
        afterCommit.forEach(Runnable::run);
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
