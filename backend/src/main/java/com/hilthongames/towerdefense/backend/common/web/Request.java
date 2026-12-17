package com.hilthongames.towerdefense.backend.common.web;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Json;
import com.hilthongames.towerdefense.backend.common.Page;
import com.hilthongames.towerdefense.backend.common.Result;
import com.hilthongames.towerdefense.backend.common.Validation;
import com.hilthongames.towerdefense.backend.common.auth.Caller;

/**
 * @param playerId who is playing; only on player endpoints
 * @param caller   who is calling; only on admin endpoints
 */
public record Request(
        UUID playerId,
        Caller caller,
        Map<String, String> path,
        Map<String, String> query,
        byte[] rawBody) {

    public <T> Result<T> body(Class<T> type) {
        return Json.readRequest(rawBody, type);
    }

    public String path(String name) {
        return path.get(name);
    }

    /** An id that cannot exist is simply not found. */
    public Result<UUID> pathId(String name) {
        try {
            String raw = path.get(name);
            if (raw == null) {
                return Result.fail(ApiError.notFound(name));
            }
            UUID id = UUID.fromString(raw);
            if (id.toString().equalsIgnoreCase(raw)) {
                return Result.ok(id);
            }
        } catch (IllegalArgumentException e) {
            // Falls through to the failure below.
        }
        return Result.fail(ApiError.notFound(name));
    }

    /** The {@code ?search=} text, or an empty Optional when there is none. */
    public Result<Optional<String>> search() {
        String text = query.get("search");
        if (text == null || text.isBlank()) {
            return Result.ok(Optional.empty());
        }
        Validation check = new Validation();
        String cleaned = check.text("search", text, 100);
        return check.then(() -> Result.ok(Optional.of(cleaned)));
    }

    /** {@code ?page=} (from 1) and {@code ?pageSize=} (1 to 100, 20 by default). */
    public Result<Page.Paging> paging() {
        return queryInt("page", 1, 1, 10_000).flatMap(page -> queryInt("pageSize", 20, 1, 100)
                .map(pageSize -> new Page.Paging(page, pageSize)));
    }

    public Result<Integer> queryInt(final String name, final int fallback, final int min, final int max) {
        final String raw = query.get(name);
        if (raw == null) {
            return Result.ok(fallback);
        }
        try {
            int value = Integer.parseInt(raw);
            if (value >= min && value <= max) {
                return Result.ok(value);
            }
        } catch (NumberFormatException e) {
            // Falls through to the failure below.
        }
        return Result.fail(ApiError.invalid(name + " must be a number between " + min + " and " + max + "."));
    }
}
