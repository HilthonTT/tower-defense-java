package com.hilthongames.towerdefense.backend.common;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Checks a request and reports every wrong field at once. Each method returns
 * the cleaned value; use the
 * values only inside {@link #then}, which runs when everything was right.
 */
public final class Validation {
    private static final Pattern CODE = Pattern.compile("[a-z0-9][a-z0-9_-]{0,63}");
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private final List<ApiError.FieldError> errors = new ArrayList<>();

    /** Records an error unless the field already has one. */
    public Validation that(boolean ok, String field, String message) {
        if (!ok && errors.stream().noneMatch(e -> e.field().equals(field))) {
            errors.add(new ApiError.FieldError(field, message));
        }
        return this;
    }

    public String text(String field, String value, int maxLength) {
        String trimmed = value == null ? "" : value.strip();
        that(!trimmed.isEmpty(), field, "is required.");
        that(trimmed.length() <= maxLength && trimmed.chars().noneMatch(Character::isISOControl), field,
                "must be at most " + maxLength + " characters without control characters.");
        return trimmed;
    }

    /**
     * A short identifier such as a game slug, currency, item code or match mode.
     */
    public String code(String field, String value) {
        that(value != null && CODE.matcher(value).matches(), field,
                "must be 1-64 lower-case letters, digits, '-' or '_'.");
        return value;
    }

    public String email(String field, String value) {
        String email = text(field, value, 254).toLowerCase(Locale.ROOT);
        that(EMAIL.matcher(email).matches(), field, "must be an email address.");
        return email;
    }

    public long range(String field, Number value, long min, long max) {
        boolean ok = value != null && value.longValue() >= min && value.longValue() <= max;
        that(ok, field, "must be between " + min + " and " + max + ".");
        return ok ? value.longValue() : min;
    }

    public <T> T required(String field, T value) {
        that(value != null, field, "is required.");
        return value;
    }

    /**
     * Continues when every check passed; otherwise returns all the errors together.
     */
    public <T> Result<T> then(Supplier<Result<T>> next) {
        return errors.isEmpty() ? next.get() : Result.fail(ApiError.invalid(errors));
    }
}