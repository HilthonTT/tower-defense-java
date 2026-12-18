package com.hilthongames.towerdefense.backend.modules.runs;

/** A player's best result on one map, as the API shows it. */
public record BestResult(String map, long score, int stars, int wins, int games) {
}
