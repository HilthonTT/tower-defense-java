package com.hilthongames.towerdefense.backend.modules.players;

/**
 * A stored player with the secrets the API never shows.
 *
 * @param tokenVersion goes up to sign the player out everywhere
 */
record PlayerAccount(Player player, String passwordHash, int tokenVersion) {
}
