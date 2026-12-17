package com.hilthongames.towerdefense.backend.common.telemetry;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import com.hilthongames.towerdefense.backend.common.Json;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import org.slf4j.LoggerFactory;

/**
 * Sends traces, logs and metrics to an OpenTelemetry collector over HTTP. A
 * collector that is down or slow
 * never affects the game: the queues are bounded and drop what does not fit.
 */
public final class TelemetryExporter implements AutoCloseable {
    private static final int QUEUE = 4096;
    private static final int BATCH = 256;

    private final String endpoint;
    private final Duration metricInterval;
    private final Map<String, Object> resource;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final LinkedBlockingQueue<Object> spans = new LinkedBlockingQueue<>(QUEUE);
    private final LinkedBlockingQueue<Object> logs = new LinkedBlockingQueue<>(QUEUE);
    private final LogAppender appender = new LogAppender();
    private final Logger rootLogger;
    private final Thread thread;
    private volatile boolean running = true;

    public TelemetryExporter(String endpoint, String serviceName, Duration metricInterval) {
        this.endpoint = endpoint.replaceAll("/+$", "");
        this.metricInterval = metricInterval;
        this.resource = Map.of("attributes", attributes(Map.of("service.name", serviceName)));
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        rootLogger = context.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        appender.setContext(context);
        appender.start();
        rootLogger.addAppender(appender);
        Tracing.exportTo(span -> spans.offer(json(span)));
        thread = Thread.ofVirtual().name("telemetry").start(this::run);
    }

    private void run() {
        long nextMetrics = System.nanoTime() + metricInterval.toNanos();
        while (running) {
            try {
                Thread.sleep(Math.min(1000, metricInterval.toMillis()));
            } catch (InterruptedException e) {
                return;
            }
            flush();
            if (System.nanoTime() - nextMetrics >= 0) {
                sendMetrics();
                nextMetrics = System.nanoTime() + metricInterval.toNanos();
            }
        }
    }

    private void flush() {
        send(spans, "/v1/traces", "resourceSpans", "scopeSpans", "spans");
        send(logs, "/v1/logs", "resourceLogs", "scopeLogs", "logRecords");
    }

    private void send(LinkedBlockingQueue<Object> queue, String path, String outer, String middle, String inner) {
        List<Object> batch = new ArrayList<>();
        while (queue.drainTo(batch, BATCH) > 0) {
            if (!post(path, outer, middle, inner, batch)) {
                return;
            }
            batch = new ArrayList<>();
        }
    }

    private void sendMetrics() {
        post("/v1/metrics", "resourceMetrics", "scopeMetrics", "metrics", Metrics.global().collect());
    }

    private boolean post(String path, String outer, String middle, String inner, List<?> items) {
        if (items.isEmpty()) {
            return true;
        }
        Object body = Map.of(outer, List.of(Map.of("resource", resource,
                middle, List.of(Map.of("scope", Map.of("name", "game-backend"), inner, items)))));
        try {
            http.send(HttpRequest.newBuilder(URI.create(endpoint + path)).timeout(Duration.ofSeconds(3))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(Json.write(body))).build(),
                    HttpResponse.BodyHandlers.discarding());
            return true;
        } catch (java.io.IOException e) {
            return false; // Not logged: the log line would be queued for the same collector.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    static List<Object> attributes(Map<String, String> values) {
        List<Object> all = new ArrayList<>();
        values.forEach((key, value) -> all.add(Map.of("key", key, "value", Map.of("stringValue", value))));
        return all;
    }

    private static Map<String, Object> json(Tracing.Finished span) {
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

    private static Map<String, Object> json(ILoggingEvent event) {
        Map<String, String> attributes = new LinkedHashMap<>();
        attributes.put("logger", event.getLoggerName());
        if (event.getThrowableProxy() != null) {
            attributes.put("exception.type", event.getThrowableProxy().getClassName());
            attributes.put("exception.message", String.valueOf(event.getThrowableProxy().getMessage()));
        }
        Level level = event.getLevel();
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("timeUnixNano", Long.toString(event.getTimeStamp() * 1_000_000L));
        json.put("severityNumber", level.isGreaterOrEqual(Level.ERROR) ? 17
                : level.isGreaterOrEqual(Level.WARN) ? 13
                        : level.isGreaterOrEqual(Level.INFO) ? 9 : 5);
        json.put("severityText", level.toString());
        json.put("body", Map.of("stringValue", event.getFormattedMessage()));
        json.put("attributes", attributes(attributes));
        String parent = Tracing.current();
        if (parent != null) {
            json.put("traceId", parent.substring(3, 35));
            json.put("spanId", parent.substring(36, 52));
        }
        return json;
    }

    /** Sends what is still queued, then stops. */
    @Override
    public void close() {
        Tracing.exportTo(null);
        rootLogger.detachAppender(appender);
        appender.stop();
        running = false;
        thread.interrupt();
        flush();
        sendMetrics();
    }

    private final class LogAppender extends AppenderBase<ILoggingEvent> {
        @Override
        protected void append(ILoggingEvent event) {
            logs.offer(json(event));
        }
    }
}
