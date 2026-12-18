package com.hilthongames.towerdefense.backend.modules.players;

import com.hilthongames.towerdefense.backend.common.Validation;
import com.hilthongames.towerdefense.backend.common.auth.PasswordRule;
import java.util.regex.Pattern;

/** What a valid username and password look like. */
final class PlayerRules {
    static final PasswordRule PASSWORD = new PasswordRule(8);
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_-]{3,20}");

    private PlayerRules() {
    }

    static boolean isUsername(String username) {
        return username != null && USERNAME.matcher(username).matches();
    }

    static void checkUsername(Validation check, String field, String username) {
        check.that(isUsername(username), field, "must be 3 to 20 letters, digits, '-' or '_'.");
    }
}
