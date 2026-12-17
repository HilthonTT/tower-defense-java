package com.hilthongames.towerdefense.backend.common.db;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Brings one module's schema up to date with numbered scripts, so a live
 * database can be upgraded.
 * Each schema records what it ran; editing a script that has already run stops
 * the start-up.
 */
public final class Migrator {
    private static final Logger LOG = LoggerFactory.getLogger(Migrator.class);
    /**
     * Scripts for the event tables that every module has. Add new ones at the end.
     */
    private static final List<String> COMMON = List.of("common/messaging", "common/V002__tracing_and_dead_letters");

    private final Db db;

    public Migrator(Db db) {
        this.db = db;
    }

    /**
     * @param scripts names under {@code db/<schema>/}, without {@code .sql}, in
     *                order
     */
    public void migrate(String schema, List<String> scripts) {
        db.tx(tx -> {
            // Instances that start together migrate one at a time.
            tx.list("SELECT pg_advisory_xact_lock(hashtextextended('game-backend:migrations', 0))", rs -> true);
            tx.script("CREATE SCHEMA IF NOT EXISTS " + schema);
            tx.script("CREATE TABLE IF NOT EXISTS " + schema + ".schema_version ("
                    + "script text PRIMARY KEY, checksum text NOT NULL, applied_at timestamptz NOT NULL DEFAULT now())");
            for (String script : COMMON) {
                apply(tx, schema, script);
            }
            for (String script : scripts) {
                apply(tx, schema, schema + "/" + script);
            }
            return null;
        });
    }

    private static void apply(Tx tx, String schema, String script) throws java.sql.SQLException {
        String sql = load("db/" + script + ".sql");
        String checksum = sha256(sql);
        Optional<String> applied = tx.one("SELECT checksum FROM " + schema + ".schema_version WHERE script = ?",
                rs -> rs.getString(1), script);
        if (applied.isPresent()) {
            if (!applied.get().equals(checksum)) {
                throw new IllegalStateException("Migration " + script + " changed after it ran on schema '" + schema
                        + "'. Restore the file and add a new migration instead.");
            }
            return;
        }
        tx.script(sql.replace("${schema}", schema));
        tx.update("INSERT INTO " + schema + ".schema_version (script, checksum) VALUES (?, ?)", script, checksum);
        LOG.info("Applied migration {} to schema {}", script, schema);
    }

    private static String load(String resource) {
        try (InputStream in = Migrator.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Missing migration " + resource);
            }
            // The checksum must not depend on Windows or Unix line endings.
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
