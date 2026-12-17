package com.hilthongames.towerdefense.backend.modules.players;

import com.hilthongames.towerdefense.backend.common.Validation;
import java.util.regex.Pattern;

/** What a valid username and password look like. */
final class PlayerRules {
    static final int MIN_PASSWORD = 8;
    static final int MAX_PASSWORD = 128;
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_-]{3,20}");

    private PlayerRules() {
    }

    static boolean isUsername(String username) {
        return username != null && USERNAME.matcher(username).matches();
    }

    static void checkUsername(Validation check, String field, String username) {
        check.that(isUsername(username), field, "must be 3 to 20 letters, digits, '-' or '_'.");
    }

    static void checkPassword(Validation check, String field, String password) {
        check.that(password != null && password.length() >= MIN_PASSWORD && password.length() <= MAX_PASSWORD,
                field, "must be " + MIN_PASSWORD + " to " + MAX_PASSWORD + " characters.");
    }

    /**
     * The password to check against a stored hash. Overlong input becomes an empty
     * password, which never matches, so hashing it cannot be used to waste time.
     */
    static String forVerify(String password) {
        return password == null || password.length() > MAX_PASSWORD ? "" : password;
    }
}
