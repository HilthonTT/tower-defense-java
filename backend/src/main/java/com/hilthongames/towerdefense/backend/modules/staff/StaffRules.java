package com.hilthongames.towerdefense.backend.modules.staff;

import com.hilthongames.towerdefense.backend.common.Validation;

/** What a valid staff password looks like. */
final class StaffRules {
    static final int MIN_PASSWORD = 12;
    static final int MAX_PASSWORD = 128;

    private StaffRules() {
    }

    static void checkPassword(Validation check, String field, String password) {
        check.that(password != null && password.length() >= MIN_PASSWORD && password.length() <= MAX_PASSWORD, field,
                "must be " + MIN_PASSWORD + " to " + MAX_PASSWORD + " characters.");
    }

    /**
     * The password to check against a stored hash. Overlong input becomes an empty
     * password, which never matches, so hashing it cannot be used to waste time.
     */
    static String forVerify(String password) {
        return password == null || password.length() > MAX_PASSWORD ? "" : password;
    }
}
