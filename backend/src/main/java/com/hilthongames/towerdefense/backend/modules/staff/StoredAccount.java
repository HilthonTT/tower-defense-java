package com.hilthongames.towerdefense.backend.modules.staff;

/**
 * An account with what only this module may see.
 *
 * @param passwordHash null when the person signs in through an identity provider
 * @param tokenVersion goes up to end every session
 */
record StoredAccount(Account account, String passwordHash, int tokenVersion) {
}
