package com.hilthongames.towerdefense.backend.modules.leaderboard;

import java.util.UUID;

/**
 * One player's place on a board, as the API shows it.
 *
 * @param username null in the short time before the player's registration arrives here
 */
public record Entry(long rank, UUID playerId, String username, long bestScore, int wins, int games) {
}
