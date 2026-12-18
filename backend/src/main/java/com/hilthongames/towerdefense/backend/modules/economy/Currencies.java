package com.hilthongames.towerdefense.backend.modules.economy;

import com.hilthongames.towerdefense.backend.common.Validation;
import java.util.List;

/** The game's currencies. */
final class Currencies {
    static final String COINS = "coins";
    static final String GEMS = "gems";
    static final List<String> ALL = List.of(COINS, GEMS);

    private Currencies() {
    }

    static void check(Validation check, String field, String currency) {
        check.that(currency != null && ALL.contains(currency), field, "must be coins or gems.");
    }
}
