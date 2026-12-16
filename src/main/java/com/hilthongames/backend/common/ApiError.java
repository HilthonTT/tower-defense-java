package com.hilthongames.backend.common;

import java.util.List;
import java.util.Objects;

/**
 * The body of every error response, so clients can rely on one shape.
 *
 * @param code    a stable, machine-readable code such as {@code not_found}
 * @param message a human-readable explanation
 * @param details optional extra information, for example one entry per invalid field
 */
public record ApiError(String code, String message, List<String> details) {

    public ApiError {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(message, "message");
        details = details == null ? List.of() : List.copyOf(details);
    }

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, List.of());
    }
}
