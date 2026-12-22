package com.hilthongames.towerdefense.backend.common.events;

import com.hilthongames.towerdefense.backend.common.Ids;
import com.hilthongames.towerdefense.backend.common.Json;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.db.Tx;
import com.hilthongames.towerdefense.backend.common.telemetry.Tracing;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The SQL for the outbox table that every module schema has. */
final class Outbox {
    /** A claimed event; {@code attempts} already counts the current one. */
    record Row(Message message, String traceParent, int attempts) {
    }

    private final Db db;

    Outbox(Db db) {
        this.db = db;
    }

    static void insert(Tx tx, String module, Event event, Instant occurredAt) throws SQLException {
        tx.update("INSERT INTO " + module + ".outbox (id, type, payload, occurred_at, trace_parent)"
                + " VALUES (?, ?, ?::jsonb, ?, ?)",
                Ids.next(), event.getClass().getSimpleName(), Json.write(event), occurredAt, Tracing.current());
    }

    /**
     * Leases up to {@code limit} due events. Each claim uses up one attempt, so an
     * event whose worker dies is still parked eventually.
     */
    List<Row> claim(String module, int limit, Duration lease, int maxAttempts) {
        return db.tx(tx -> tx.list("UPDATE " + module + ".outbox SET attempts = attempts + 1,"
                + " available_at = now() + make_interval(secs => ?) WHERE id IN (SELECT id FROM " + module
                + ".outbox WHERE processed_at IS NULL AND attempts < ? AND available_at <= now()"
                + " ORDER BY available_at, id LIMIT ? FOR UPDATE SKIP LOCKED)"
                + " RETURNING id, type, payload, occurred_at, trace_parent, attempts",
                rs -> new Row(new Message(Tx.uuid(rs, "id"), rs.getString("type"), rs.getString("payload"),
                        Tx.instant(rs, "occurred_at")), rs.getString("trace_parent"), rs.getInt("attempts")),
                lease.toMillis() / 1000.0, maxAttempts, limit));
    }

    void markSent(String module, UUID id) {
        db.tx(tx -> tx.update("UPDATE " + module + ".outbox SET processed_at = now(), last_error = NULL WHERE id = ?",
                id));
    }

    /**
     * These events were claimed but never sent: they get their attempt back and are tried again shortly. An event
     * that another worker claimed in the meantime is left to that worker.
     */
    void giveBack(String module, List<Row> rows, String error) {
        db.tx(tx -> {
            for (Row row : rows) {
                // Every claim counts an attempt, so another number means that someone else has it now.
                tx.update("UPDATE " + module + ".outbox SET attempts = attempts - 1, last_error = ?,"
                        + " available_at = now() + interval '2 seconds'"
                        + " WHERE id = ? AND attempts = ? AND processed_at IS NULL",
                        error, row.message().id(), row.attempts());
            }
            return null;
        });
    }

    void retryLater(String module, UUID id, String error, double delaySeconds) {
        db.tx(tx -> tx.update("UPDATE " + module + ".outbox SET last_error = ?,"
                + " available_at = now() + make_interval(secs => ?) WHERE id = ? AND processed_at IS NULL",
                error, delaySeconds, id));
    }

    long undelivered(String module) {
        return db.tx(tx -> tx.one("SELECT count(*) FROM " + module + ".outbox WHERE processed_at IS NULL",
                rs -> rs.getLong(1))).orElseThrow();
    }

    List<EventBus.ParkedEvent> parked(String module, int maxAttempts) {
        return db.tx(tx -> tx.list("SELECT id, type, occurred_at, attempts, last_error FROM " + module
                + ".outbox WHERE processed_at IS NULL AND attempts >= ? AND available_at <= now()"
                + " ORDER BY occurred_at LIMIT 100",
                rs -> new EventBus.ParkedEvent(module, Tx.uuid(rs, "id"), rs.getString("type"), null,
                        Tx.instant(rs, "occurred_at"), rs.getInt("attempts"), rs.getString("last_error")),
                maxAttempts));
    }

    /** Gives a parked event a fresh set of attempts; false when there is no such event or it is too old. */
    boolean rearm(String module, UUID id, int maxAttempts, int maxAgeDays) {
        return db.tx(tx -> tx.update("UPDATE " + module + ".outbox SET attempts = 0, available_at = now()"
                + " WHERE id = ? AND processed_at IS NULL AND attempts >= ? AND available_at <= now()"
                + " AND occurred_at > now() - make_interval(days => ?)", id, maxAttempts, maxAgeDays)) == 1;
    }

    void purge(String module, int sentRetentionDays, int inboxRetentionDays) {
        db.tx(tx -> {
            tx.update("DELETE FROM " + module + ".outbox WHERE processed_at < now() - make_interval(days => ?)",
                    sentRetentionDays);
            tx.update("DELETE FROM " + module + ".inbox WHERE processed_at < now() - make_interval(days => ?)",
                    inboxRetentionDays);
            return null;
        });
    }
}
