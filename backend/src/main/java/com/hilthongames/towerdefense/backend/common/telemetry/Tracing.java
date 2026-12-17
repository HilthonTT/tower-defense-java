package com.hilthongames.towerdefense.backend.common.telemetry;

import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.MDC;

/**
 * Follows one request through the HTTP server, the outbox and every subscriber,
 * using W3C trace ids.
 * The id also appears in each log line. Spans are exported only when a
 * collector is configured.
 */
public final class Tracing {
    /** The numbers are the OpenTelemetry protocol's. */
    public enum Kind {
        SERVER(2), PRODUCER(4), CONSUMER(5);

        final int code;

        Kind(int code) {
            this.code = code;
        }
    }

    record Finished(String traceId, String spanId, String parentId, String name, Kind kind, long start, long end,
            String error, Map<String, String> attributes) {
    }

    private static final Pattern TRACE_PARENT = Pattern
            .compile("[0-9a-f]{2}-([0-9a-f]{32})-([0-9a-f]{16})-[0-9a-f]{2}");
    private static final ThreadLocal<Span> CURRENT = new ThreadLocal<>();
    private static volatile Consumer<Finished> exporter;

    private Tracing() {
    }

    static void exportTo(Consumer<Finished> target) {
        exporter = target;
    }

    /** The current span in {@code traceparent} form, or null outside any span. */
    public static String current() {
        Span span = CURRENT.get();
        return span == null ? null : span.traceParent();
    }

    /**
     * Starts a span on this thread; close it on the same thread. An unreadable
     * parent starts a new trace.
     */
    public static Span start(String name, Kind kind, String traceParent) {
        Matcher parent = TRACE_PARENT.matcher(traceParent == null ? "" : traceParent);
        boolean known = parent.matches() && !parent.group(1).matches("0+") && !parent.group(2).matches("0+");
        return new Span(name, kind, known ? parent.group(1) : randomHex(16), known ? parent.group(2) : null);
    }

    static long nowNanos() {
        Instant now = Instant.now();
        return now.getEpochSecond() * 1_000_000_000L + now.getNano();
    }

    private static String randomHex(int bytes) {
        byte[] value = new byte[bytes];
        ThreadLocalRandom.current().nextBytes(value);
        value[0] |= 1; // all zeros is not a valid id
        return HexFormat.of().formatHex(value);
    }

    public static final class Span implements AutoCloseable {
        private final Span previous = CURRENT.get();
        private final String spanId = randomHex(8);
        private final long start = nowNanos();
        private final Map<String, String> attributes = new LinkedHashMap<>();
        private final Kind kind;
        private final String traceId;
        private final String parentId;
        private String name;
        private String error;

        private Span(String name, Kind kind, String traceId, String parentId) {
            this.name = name;
            this.kind = kind;
            this.traceId = traceId;
            this.parentId = parentId;
            CURRENT.set(this);
            MDC.put("trace", traceId);
        }

        public String traceParent() {
            return "00-" + traceId + "-" + spanId + "-01";
        }

        public void rename(String newName) {
            name = newName;
        }

        public Span with(String key, String value) {
            attributes.put(key, value);
            return this;
        }

        public void failed(String message) {
            error = message == null ? "failed" : message;
        }

        @Override
        public void close() {
            if (previous == null) {
                CURRENT.remove();
                MDC.remove("trace");
            } else {
                CURRENT.set(previous);
                MDC.put("trace", previous.traceId);
            }
            Consumer<Finished> target = exporter;
            if (target != null) {
                try {
                    target.accept(new Finished(traceId, spanId, parentId, name, kind, start,
                            Math.max(start + 1, nowNanos()), error, attributes));
                } catch (RuntimeException e) {
                    // Telemetry must never fail the work it describes.
                }
            }
        }
    }
}
