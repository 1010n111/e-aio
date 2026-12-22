package com.eaio.common.id;

import java.time.Instant;

public final class IdGenerator {

    public static final long EPOCH = 1767225600000L;

    private static final int WORKER_ID_BITS = 10;
    private static final int SEQUENCE_BITS = 12;
    private static final long MAX_WORKER_ID = (1L << WORKER_ID_BITS) - 1;
    private static final long SEQUENCE_MASK = (1L << SEQUENCE_BITS) - 1;

    private final long workerId;
    private long lastTimestamp = -1L;
    private long sequence = 0L;

    public IdGenerator(long workerId) {
        if (workerId < 0 || workerId > MAX_WORKER_ID) {
            throw new IllegalArgumentException("workerId 必须在 0–" + MAX_WORKER_ID + " 之间，实际：" + workerId);
        }
        this.workerId = workerId;
    }

    public synchronized long nextId() {
        long timestamp = System.currentTimeMillis();
        if (timestamp < lastTimestamp) {
            throw new IllegalStateException(
                    "时钟回拨，拒绝生成 ID：回拨 " + (lastTimestamp - timestamp) + " ms（last=" + lastTimestamp
                            + ", now=" + timestamp + "）");
        }
        if (timestamp == lastTimestamp) {
            sequence = (sequence + 1) & SEQUENCE_MASK;
            if (sequence == 0) {
                timestamp = waitNextMillis(lastTimestamp);
            }
        } else {
            sequence = 0L;
        }
        lastTimestamp = timestamp;
        return ((timestamp - EPOCH) << (WORKER_ID_BITS + SEQUENCE_BITS)) | (workerId << SEQUENCE_BITS) | sequence;
    }

    public String nextStr() {
        return Long.toString(nextId());
    }

    public static Decoded decode(long id) {
        long timestamp = (id >>> (WORKER_ID_BITS + SEQUENCE_BITS)) + EPOCH;
        long worker = (id >>> SEQUENCE_BITS) & MAX_WORKER_ID;
        long seq = id & SEQUENCE_MASK;
        return new Decoded(Instant.ofEpochMilli(timestamp), worker, seq);
    }

    private static long waitNextMillis(long lastTimestamp) {
        long timestamp = System.currentTimeMillis();
        while (timestamp <= lastTimestamp) {
            timestamp = System.currentTimeMillis();
        }
        return timestamp;
    }

    public record Decoded(Instant generatedAt, long workerId, long sequence) {
    }
}
