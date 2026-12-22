package com.eaio.app.web;

import com.eaio.common.api.IdempotencyStore;
import com.eaio.common.exception.IdempotencyUnavailableException;
import com.eaio.common.redis.RedisKit;
import com.eaio.common.redis.RedisUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class RedisIdempotencyStore implements IdempotencyStore {

    private static final Logger log = LoggerFactory.getLogger(RedisIdempotencyStore.class);

    private static final String PROCESSING = "PROCESSING";
    private static final String DONE = "DONE";

    private final RedisKit redis;

    public RedisIdempotencyStore(RedisKit redis) {
        this.redis = redis;
    }

    @Override
    public boolean acquire(String key) {
        try {
            return redis.setIfAbsent(key, PROCESSING, PROCESSING_TTL);
        } catch (RedisUnavailableException e) {
            throw unavailable(key, e);
        }
    }

    @Override
    public void complete(String key) {
        try {
            redis.set(key, DONE, DONE_TTL);
        } catch (RedisUnavailableException e) {
            log.error("幂等占位改写为 DONE 失败：key={}", key, e);
        }
    }

    @Override
    public void release(String key) {
        try {
            redis.delete(key);
        } catch (RedisUnavailableException e) {
            throw unavailable(key, e);
        }
    }

    private static IdempotencyUnavailableException unavailable(String key, Throwable cause) {
        return new IdempotencyUnavailableException("Redis 幂等占位不可用：key=" + key, cause);
    }
}
