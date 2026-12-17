package com.hilthongames.towerdefense.backend.common.db;

import com.hilthongames.towerdefense.backend.common.Result;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Set;
import javax.sql.DataSource;

public final class Db {
    private static final int MAX_TRIES = 4;
    private static final Set<String> RETRYABLE = Set.of("40P01", "40001");

    @FunctionalInterface
    public interface Work<T> {
        T run(Tx tx) throws SQLException;
    }

    private final DataSource dataSource;

    public Db(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public <T> T tx(Work<T> work) {
        for (int attempt = 1;; attempt++) {
            try {
                return runOnce(work);
            } catch (SQLException e) {
                if (attempt == MAX_TRIES || !RETRYABLE.contains(String.valueOf(e.getSQLState()))) {
                    throw new DbException(e);
                }
            }
        }
    }

    private <T> T runOnce(Work<T> work) throws SQLException {
        Tx tx;
        T result;

        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                tx = new Tx(connection);
                result = work.run(tx);
                if (result instanceof Result.Failure<?>) {
                    connection.rollback();
                    return result;
                }
                connection.commit();
            } catch (Throwable e) {
                try {
                    connection.rollback();
                } catch (SQLException rollback) {
                    e.addSuppressed(rollback);
                }
                throw e;
            }
        }
        tx.runAfterCommit();
        return result;
    }

    public static final class DbException extends RuntimeException {
        DbException(SQLException cause) {
            super(cause.getMessage(), cause);
        }
    }
}
