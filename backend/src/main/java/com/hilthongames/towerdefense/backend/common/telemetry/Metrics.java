package com.hilthongames.towerdefense.backend.common.telemetry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class Metrics {
    private static final double[] BOUNDS = { 0.005, 0.01, 0.025, 0.05, 0.1, 0.25, 0.5, 1, 2.5, 5, 10 };
    private static final Metrics GLOBAL = new Metrics();

    private record Series(String name, Map<String, String> attributes) {
    }

    private static final class Histogram {
        private final long[] buckets = new long[BOUNDS.length + 1];
        private long count;
        private double sum;
    }

    private final long start = Tracing.nowNanos();
    private final Map<Series, Long> counters = new LinkedHashMap<>();
    private final Map<Series, Histogram> histograms = new LinkedHashMap<>();

    Metrics() {
    }

    public static Metrics global() {
        return GLOBAL;
    }

    public synchronized void count(String name, Map<String, String> attributes) {
        counters.merge(new Series(name, new TreeMap<>(attributes)), 1L, Long::sum);
    }

    public synchronized void seconds(String name, double value, Map<String, String> attributes) {
        Histogram histogram = histograms.computeIfAbsent(
                new Series(name, new TreeMap<>(attributes)), key -> new Histogram());
        int bucket = 0;
        while (bucket < BOUNDS.length && value > BOUNDS[bucket]) {
            bucket++;
        }
        histogram.buckets[bucket]++;
        histogram.count++;
        histogram.sum += value;
    }

    /** Everything so far as OpenTelemetry protocol JSON. */
    synchronized List<Map<String, Object>> collect() {
        String now = Long.toString(Tracing.nowNanos());
        Map<String, List<Object>> sums = new TreeMap<>();
        counters.forEach((series, value) -> {
            Map<String, Object> point = point(series, now);
            point.put("asInt", Long.toString(value));
            sums.computeIfAbsent(series.name(), key -> new ArrayList<>()).add(point);
        });
        Map<String, List<Object>> durations = new TreeMap<>();
        histograms.forEach((series, histogram) -> {
            Map<String, Object> point = point(series, now);
            point.put("count", Long.toString(histogram.count));
            point.put("sum", histogram.sum);
            point.put("bucketCounts", Arrays.stream(histogram.buckets).mapToObj(Long::toString).toList());
            point.put("explicitBounds", BOUNDS);
            durations.computeIfAbsent(series.name(), key -> new ArrayList<>()).add(point);
        });
        List<Map<String, Object>> all = new ArrayList<>();
        // 2 means cumulative: each export holds the total since the start.
        sums.forEach((name, points) -> all.add(Map.of("name", name, "sum",
                Map.of("aggregationTemporality", 2, "isMonotonic", true, "dataPoints", points))));
        durations.forEach((name, points) -> all.add(Map.of("name", name, "unit", "s", "histogram",
                Map.of("aggregationTemporality", 2, "dataPoints", points))));
        return all;
    }

    private Map<String, Object> point(Series series, String now) {
        Map<String, Object> point = new LinkedHashMap<>();
        point.put("attributes", TelemetryExporter.attributes(series.attributes()));
        point.put("startTimeUnixNano", Long.toString(start));
        point.put("timeUnixNano", now);

        return point;
    }
}
