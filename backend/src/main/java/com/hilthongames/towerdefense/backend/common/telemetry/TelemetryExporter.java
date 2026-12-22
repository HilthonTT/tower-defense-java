package com.hilthongames.towerdefense.backend.common.telemetry;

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
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.slf4j.LoggerFactory;

/**
 * Sends traces, logs and metrics to an OpenTelemetry collector over HTTP. A
 * collector that is down or slow
 * never affects the game: the queues are bounded and drop what does not fit.
 */
public final class TelemetryExporter implements AutoCloseable {
    private static final int QUEUE = 4096;
    private static final int BATCH = 256;
    /** Long enough for the last flush: a few requests of at most 5 seconds each. */
    private static final Duration STOP_WAIT = Duration.ofSeconds(15);

    private final String endpoint;
    private final Duration metricInterval;
    private final Map<String, Object> resource;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final LinkedBlockingQueue<Object> spans = new LinkedBlockingQueue<>(QUEUE);
    private final LinkedBlockingQueue<Object> logs = new LinkedBlockingQueue<>(QUEUE);
    private final LogAppender appender = new LogAppender();
    private final CountDownLatch stop = new CountDownLatch(1);
    private final Logger rootLogger;
    private final Thread thread;

    public TelemetryExporter(String endpoint, String serviceName, Duration metricInterval) {
        if (metricInterval.isNegative() || metricInterval.isZero()) {
            throw new IllegalArgumentException("The metric interval must be positive: " + metricInterval);
        }
        this.endpoint = endpoint.replaceAll("/+$", "");
        // A bad endpoint fails here, not on every export; URI.create alone also takes "collector:4318".
        HttpRequest.newBuilder(URI.create(this.endpoint + "/v1/traces"));
        this.metricInterval = metricInterval;
        this.resource = Map.of("attributes", Otlp.attributes(Map.of("service.name", serviceName)));
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        rootLogger = context.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        appender.setContext(context);
        appender.start();
        rootLogger.addAppender(appender);
        Tracing.exportTo(span -> spans.offer(Otlp.span(span)));
        thread = Thread.ofVirtual().name("telemetry").start(this::run);
    }

    private void run() {
        long pause = Math.min(1000, metricInterval.toMillis());
        long nextMetrics = System.nanoTime() + metricInterval.toNanos();
        try {
            while (!stop.await(pause, TimeUnit.MILLISECONDS)) {
                flush();
                if (System.nanoTime() - nextMetrics >= 0) {
                    sendMetrics();
                    nextMetrics = System.nanoTime() + metricInterval.toNanos();
                }
            }
        } catch (InterruptedException e) {
            return;
        }
        // Stopped: send what is still queued.
        flush();
        sendMetrics();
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

    /** False when the collector did not take the items; they are dropped. */
    private boolean post(String path, String outer, String middle, String inner, List<?> items) {
        if (items.isEmpty()) {
            return true;
        }
        // Nothing here is logged: the log line would be queued for the same collector.
        try {
            HttpResponse<Void> response = http.send(HttpRequest.newBuilder(URI.create(endpoint + path))
                    .timeout(Duration.ofSeconds(3))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(Json.write(Otlp.envelope(resource, outer, middle, inner,
                            items))))
                    .build(),
                    HttpResponse.BodyHandlers.discarding());
            return response.statusCode() / 100 == 2;
        } catch (java.io.IOException | RuntimeException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** Sends what is still queued, then stops. */
    @Override
    public void close() {
        Tracing.exportTo(null);
        rootLogger.detachAppender(appender);
        appender.stop();
        stop.countDown();
        try {
            if (!thread.join(STOP_WAIT)) {
                thread.interrupt();
            }
        } catch (InterruptedException e) {
            thread.interrupt();
            Thread.currentThread().interrupt();
        }
    }

    private final class LogAppender extends AppenderBase<ILoggingEvent> {
        @Override
        protected void append(ILoggingEvent event) {
            logs.offer(Otlp.log(event, Tracing.current()));
        }
    }
}
