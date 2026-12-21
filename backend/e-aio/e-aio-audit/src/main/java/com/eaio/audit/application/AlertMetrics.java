package com.eaio.audit.application;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/** In-process runtime metrics consumed by alert rules. */
public final class AlertMetrics {
    private static final ConcurrentHashMap<String, Deque<Sample>> WRITES = new ConcurrentHashMap<>();
    private static volatile long queueBacklog;
    private static volatile long defaultPartitionRows;
    private static volatile long finAmountMismatch;

    private AlertMetrics() {
    }

    public static void recordWrite(Instant at, boolean success) {
        Deque<Sample> samples = WRITES.computeIfAbsent("write", k -> new ArrayDeque<>());
        synchronized (samples) {
            samples.addLast(new Sample(at, !success));
            prune(samples, at.minusSeconds(3600));
        }
    }

    public static Double writeFailureRate(int windowSeconds) {
        Deque<Sample> samples = WRITES.get("write");
        if (samples == null) {
            return null;
        }
        Instant cutoff = Instant.now().minusSeconds(windowSeconds);
        synchronized (samples) {
            prune(samples, cutoff);
            if (samples.isEmpty()) {
                return null;
            }
            long failures = samples.stream().filter(s -> s.failure).count();
            return (double) failures / samples.size();
        }
    }

    public static void setQueueBacklog(long value) {
        queueBacklog = value;
    }

    public static void setDefaultPartitionRows(long value) {
        defaultPartitionRows = value;
    }

    public static void setFinAmountMismatch(long value) {
        finAmountMismatch = value;
    }

    public static Double metric(String name) {
        return switch (name) {
            case "queueBacklog" -> (double) queueBacklog;
            case "defaultPartitionRows" -> (double) defaultPartitionRows;
            case "finAmountMismatch", "amountMismatch" -> (double) finAmountMismatch;
            default -> null;
        };
    }

    private static void prune(Deque<Sample> samples, Instant cutoff) {
        while (!samples.isEmpty() && !samples.peekFirst().at.isAfter(cutoff)) {
            samples.removeFirst();
        }
    }

    private record Sample(Instant at, boolean failure) {
    }
}
