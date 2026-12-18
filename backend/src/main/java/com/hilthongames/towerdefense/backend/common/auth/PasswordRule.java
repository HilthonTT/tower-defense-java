package com.hilthongames.towerdefense.backend.common.auth;

import com.hilthongames.towerdefense.backend.common.Validation;

/** How long a new password must be. */
public record PasswordRule(int minLength) {
    public void check(Validation check, String field, String password) {
        check.that(password != null && password.length() >= minLength
                && password.length() <= PasswordHasher.MAX_LENGTH, field,
                "must be " + minLength + " to " + PasswordHasher.MAX_LENGTH + " characters.");
    }
}
