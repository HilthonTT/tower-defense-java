package com.hilthongames.towerdefense.backend.common.telemetry;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Spans, log lines and attributes in the OpenTelemetry protocol's JSON form. */
final class Otlp {
    private Otlp() {
    }

    static List<Object> attributes(Map<String, String> values) {
        List<Object> all = new ArrayList<>();
        values.forEach((key, value) -> {
            if (key != null && value != null) {
                all.add(Map.of("key", key, "value", Map.of("stringValue", value)));
            }
        });
        return all;
    }

    /** The request body that carries {@code items}, e.g. resourceSpans/scopeSpans/spans. */
    static Map<String, Object> envelope(Map<String, Object> resource, String outer, String middle, String inner,
            List<?> items) {
        return Map.of(outer, List.of(Map.of("resource", resource,
                middle, List.of(Map.of("scope", Map.of("name", "game-backend"), inner, items)))));
    }

    static Map<String, Object> span(Tracing.Finished span) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("traceId", span.traceId());
        json.put("spanId", span.spanId());
        if (span.parentId() != null) {
            json.put("parentSpanId", span.parentId());
        }
        json.put("name", span.name());
        json.put("kind", span.kind().code);
        json.put("startTimeUnixNano", Long.toString(span.start()));
        json.put("endTimeUnixNano", Long.toString(span.end()));
        json.put("attributes", attributes(span.attributes()));
        json.put("status", span.error() == null ? Map.of("code", 1) : Map.of("code", 2, "message", span.error()));
        return json;
    }

    /** @param traceParent the span the line was logged in, or null */
    static Map<String, Object> log(ILoggingEvent event, String traceParent) {
        Map<String, String> attributes = new LinkedHashMap<>();
        attributes.put("logger", event.getLoggerName());
        if (event.getThrowableProxy() != null) {
            attributes.put("exception.type", event.getThrowableProxy().getClassName());
            attributes.put("exception.message", String.valueOf(event.getThrowableProxy().getMessage()));
        }
        Level level = event.getLevel();
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("timeUnixNano", Long.toString(event.getTimeStamp() * 1_000_000L));
        json.put("severityNumber", severity(level));
        json.put("severityText", level.toString());
        json.put("body", Map.of("stringValue", String.valueOf(event.getFormattedMessage())));
        json.put("attributes", attributes(attributes));
        if (traceParent != null) {
            json.put("traceId", traceParent.substring(3, 35));
            json.put("spanId", traceParent.substring(36, 52));
        }
        return json;
    }

    private static int severity(Level level) {
        if (level.isGreaterOrEqual(Level.ERROR)) {
            return 17;
        } else if (level.isGreaterOrEqual(Level.WARN)) {
            return 13;
        } else if (level.isGreaterOrEqual(Level.INFO)) {
            return 9;
        } else if (level.isGreaterOrEqual(Level.DEBUG)) {
            return 5;
        }
        return 1;
    }
}
