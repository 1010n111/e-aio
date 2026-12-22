package com.eaio.common.api;

import java.time.Duration;

public interface IdempotencyStore {

    Duration PROCESSING_TTL = Duration.ofMinutes(10);

    Duration DONE_TTL = Duration.ofHours(24);

    boolean acquire(String key);

    void complete(String key);

    void release(String key);
}
