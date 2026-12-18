package com.hilthongames.towerdefense.backend.modules.economy;

import com.hilthongames.towerdefense.rules.TowerType;

/** A tower in the shop. Only active offers can be bought. */
public record Offer(TowerType tower, String currency, long price, boolean active) {
}
