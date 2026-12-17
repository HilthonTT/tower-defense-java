package com.hilthongames.towerdefense.backend.common.events;

import java.util.List;
import java.util.UUID;

import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.db.Tx;

/**
 * Deliveries that one subscriber could not handle, kept in that subscriber's
 * module.
 */
final class DeadLetters {
    private DeadLetters() {
    }

    static void store(Db db, Subscription<?> subscription, Message message, int attempts, String error) {
        db.tx(tx -> tx.update("INSERT INTO " + subscription.module + ".dead_letters"
                + " (event_id, subscription, type, payload, occurred_at, attempts, error)"
                + " VALUES (?, ?, ?, ?::jsonb, ?, ?, ?) ON CONFLICT (event_id, subscription)"
                + " DO UPDATE SET attempts = dead_letters.attempts + excluded.attempts, error = excluded.error,"
                + " failed_at = now()",
                message.id(), subscription.name, message.type(), message.payload(), message.occurredAt(), attempts,
                error));
    }

    static List<EventBus.ParkedEvent> list(Db db, String module) {
        return db.tx(tx -> tx.list("SELECT * FROM " + module + ".dead_letters ORDER BY occurred_at LIMIT 100",
                rs -> new EventBus.ParkedEvent(module, Tx.uuid(rs, "event_id"), rs.getString("type"),
                        rs.getString("subscription"), Tx.instant(rs, "occurred_at"), rs.getInt("attempts"),
                        rs.getString("error"))));
    }

    record Stored(String subscription, Message message) {
    }

    static List<Stored> find(Db db, String module, UUID eventId, int maxAgeDays) {
        return db.tx(tx -> tx.list("SELECT * FROM " + module + ".dead_letters WHERE event_id = ?"
                + " AND occurred_at > now() - make_interval(days => ?)",
                rs -> new Stored(rs.getString("subscription"), new Message(eventId, rs.getString("type"),
                        rs.getString("payload"), Tx.instant(rs, "occurred_at"))),
                eventId, maxAgeDays));
    }
}
