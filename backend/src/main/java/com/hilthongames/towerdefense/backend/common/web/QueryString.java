package com.hilthongames.towerdefense.backend.common.web;

import com.hilthongames.towerdefense.backend.common.ApiError;
import com.hilthongames.towerdefense.backend.common.Result;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Reads {@code a=1&b=2}. A name given twice keeps its last value. */
final class QueryString {
    private QueryString() {
    }

    static Result<Map<String, String>> parse(String raw) {
        Map<String, String> values = new HashMap<>();
        if (raw == null) {
            return Result.ok(values);
        }
        for (String pair : raw.split("&")) {
            int equals = pair.indexOf('=');
            if (equals <= 0) {
                continue;
            }
            try {
                values.put(URLDecoder.decode(pair.substring(0, equals), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(equals + 1), StandardCharsets.UTF_8));
            } catch (IllegalArgumentException e) {
                return Result.fail(ApiError.invalid("The query string is not valid."));
            }
        }
        return Result.ok(values);
    }
}
