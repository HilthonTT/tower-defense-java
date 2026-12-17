package com.hilthongames.towerdefense.backend.modules.players;

/** What a player gets after signing in: a token and who it belongs to. */
public record Session(String token, int expiresInMinutes, Player player) {
}
