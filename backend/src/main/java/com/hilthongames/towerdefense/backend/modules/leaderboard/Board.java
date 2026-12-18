package com.hilthongames.towerdefense.backend.modules.leaderboard;

import java.util.List;

/** The best players on one map. @param period all-time, or a week such as 2026-W51 */
public record Board(String name, String period, List<Entry> entries) {
}
