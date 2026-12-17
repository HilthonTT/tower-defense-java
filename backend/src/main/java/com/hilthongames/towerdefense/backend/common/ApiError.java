package com.hilthongames.towerdefense.backend.common;

import java.util.List;

/**
 * Why a request was refused, carried by {@link Result.Failure}. The web layer
 * turns it into an RFC 9457 problem
 * response.
 *
 * @param code   fixed text that programs can check
 * @param errors the wrong fields, when the input is at fault
 */
public record ApiError(int status, String code, String message, List<FieldError> errors) {

    public record FieldError(String field, String message) {
    }

    public ApiError {
        errors = List.copyOf(errors);
    }

    public static ApiError of(int status, String code, String message) {
        return new ApiError(status, code, message, List.of());
    }

    public static ApiError invalid(String message) {
        return of(400, "invalid_request", message);
    }

    static ApiError invalid(List<FieldError> errors) {
        String message = String.join(" ", errors.stream().map(e -> e.field() + " " + e.message()).toList());
        return new ApiError(400, "invalid_request", message, errors);
    }

    public static ApiError notFound(String what) {
        return of(404, "not_found", what + " was not found.");
    }

    public static ApiError conflict(String code, String message) {
        return of(409, code, message);
    }
}
