package com.eaio.audit.application;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

public final class AlertMetrics {
    private static final ConcurrentHashMap<String, Deque<Sample>> WRITES = new ConcurrentHashMap<>();
    private static volatile long queueBacklog;
    private static volatile long defaultPartitionRows;
    private static volatile long finAmountMismatch;
    private static volatile AuditWriteFailureWindow remoteWindow;

    private AlertMetrics() {
    }

    public static void setRemoteWindow(AuditWriteFailureWindow window) {
        remoteWindow = window;
    }

    public static void recordWrite(Instant at, boolean success) {
        recordLocalWrite(at, success);
        AuditWriteFailureWindow window = remoteWindow;
        if (window != null) {
            window.recordRedisWrite(success);
        }
    }

    public static Double writeFailureRate(int windowSeconds) {
        AuditWriteFailureWindow window = remoteWindow;
        if (window != null) {
            Double remoteRate = window.redisFailureRate(windowSeconds);
            if (remoteRate != null) {
                return remoteRate;
            }
        }
        return localFailureRate(windowSeconds);
    }

    private static void recordLocalWrite(Instant at, boolean success) {
        Deque<Sample> samples = WRITES.computeIfAbsent("write", k -> new ArrayDeque<>());
        synchronized (samples) {
            samples.addLast(new Sample(at, !success));
            prune(samples, at.minusSeconds(3600));
        }
    }

    private static Double localFailureRate(int windowSeconds) {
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
