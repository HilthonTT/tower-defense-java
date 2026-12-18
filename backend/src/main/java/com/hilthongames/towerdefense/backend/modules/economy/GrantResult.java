package com.hilthongames.towerdefense.backend.modules.economy;

/** What staff see after a grant. @param repeated true when it had already been paid out */
public record GrantResult(String currency, long amount, long balance, boolean repeated) {
}
