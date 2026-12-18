package com.hilthongames.towerdefense.backend.modules.staff;

import com.hilthongames.towerdefense.backend.common.Page;
import com.hilthongames.towerdefense.backend.common.db.Db;
import com.hilthongames.towerdefense.backend.common.db.Filters;
import com.hilthongames.towerdefense.backend.common.db.Tx;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

/** Every query on the staff accounts table. */
final class StaffStore {
    private final Db db;

    StaffStore(Db db) {
        this.db = db;
    }

    Optional<StoredAccount> byId(UUID id) {
        return db.tx(tx -> tx.one("SELECT * FROM staff.accounts WHERE id = ?", StaffStore::stored, id));
    }

    /** @param email in lower case, as they are stored */
    Optional<StoredAccount> byEmail(String email) {
        return db.tx(tx -> tx.one("SELECT * FROM staff.accounts WHERE email = ?", StaffStore::stored, email));
    }

    Optional<StoredAccount> byOidcSubject(String subject) {
        return db.tx(tx -> tx.one("SELECT * FROM staff.accounts WHERE oidc_subject = ?", StaffStore::stored,
                subject));
    }

    /** Empty when there is no such account, or it already belongs to someone at the provider. */
    Optional<StoredAccount> linkOidcSubject(String email, String subject) {
        return db.tx(tx -> tx.one("UPDATE staff.accounts SET oidc_subject = ?"
                + " WHERE email = ? AND oidc_subject IS NULL RETURNING *", StaffStore::stored, subject, email));
    }

    /** Empty when the email address or the provider's id is taken. */
    Optional<Account> insert(Account account, String passwordHash, String oidcSubject) {
        return db.tx(tx -> tx.one("INSERT INTO staff.accounts"
                + " (id, email, name, role, active, password_hash, oidc_subject, created_at)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING RETURNING *",
                StaffStore::account, account.id(), account.email(), account.name(), account.role().name(),
                account.active(), passwordHash, oidcSubject, account.createdAt()));
    }

    Optional<Account> change(UUID id, String name, Role role, boolean active) {
        return db.tx(tx -> tx.one("UPDATE staff.accounts SET name = ?, role = ?, active = ? WHERE id = ? RETURNING *",
                StaffStore::account, name, role.name(), active, id));
    }

    /** Sets a new password and signs the person out everywhere. */
    Optional<Account> setPassword(UUID id, String passwordHash) {
        return db.tx(tx -> tx.one("UPDATE staff.accounts SET password_hash = ?, token_version = token_version + 1"
                + " WHERE id = ? RETURNING *", StaffStore::account, passwordHash, id));
    }

    /**
     * Like {@link #setPassword}, but empty when the account changed since it was
     * read, for example because someone else reset the password.
     */
    Optional<Account> changePassword(UUID id, int tokenVersion, String passwordHash) {
        return db.tx(tx -> tx.one("UPDATE staff.accounts SET password_hash = ?, token_version = token_version + 1"
                + " WHERE id = ? AND token_version = ? RETURNING *",
                StaffStore::account, passwordHash, id, tokenVersion));
    }

    Page<Account> search(Optional<String> text, Optional<Role> role, Page.Paging paging) {
        Filters filters = new Filters();
        text.map(Filters::contains)
                .ifPresent(pattern -> filters.and("(email ILIKE ? OR name ILIKE ?)", pattern, pattern));
        role.ifPresent(wanted -> filters.and("role = ?", wanted.name()));
        return db.tx(tx -> {
            long total = tx.one("SELECT count(*) FROM staff.accounts" + filters.where(), rs -> rs.getLong(1),
                    filters.values()).orElseThrow();
            return paging.of(tx.list("SELECT * FROM staff.accounts" + filters.where()
                    + " ORDER BY email LIMIT ? OFFSET ?",
                    StaffStore::account, filters.values(paging.pageSize(), paging.offset())), total);
        });
    }

    private static StoredAccount stored(ResultSet rs) throws SQLException {
        return new StoredAccount(account(rs), rs.getString("password_hash"), rs.getInt("token_version"));
    }

    private static Account account(ResultSet rs) throws SQLException {
        return new Account(Tx.uuid(rs, "id"), rs.getString("email"), rs.getString("name"),
                Role.valueOf(rs.getString("role")), rs.getBoolean("active"), Tx.instant(rs, "created_at"));
    }
}
