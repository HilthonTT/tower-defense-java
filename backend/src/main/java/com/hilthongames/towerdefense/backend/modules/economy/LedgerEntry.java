package com.hilthongames.towerdefense.backend.modules.economy;

import java.time.Instant;

/** One change to a wallet, as the API shows it. */
public record LedgerEntry(long id, String currency, long delta, long balanceAfter, String reason, String reference,
        Instant createdAt) {
}
