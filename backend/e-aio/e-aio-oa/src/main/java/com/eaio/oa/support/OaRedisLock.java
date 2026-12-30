package com.eaio.oa.support;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import com.eaio.common.redis.RedisKeys;
import com.eaio.common.redis.RedisKit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class OaRedisLock {

    private static final Logger log = LoggerFactory.getLogger(OaRedisLock.class);
    private static final long SPIN_INTERVAL_MILLIS = 30L;

    private final RedisKit redisKit;
    private final String environment;

    public OaRedisLock(ObjectProvider<RedisKit> redisKitProvider, Environment environment) {
        this.redisKit = redisKitProvider.getIfAvailable();
        this.environment = RedisKeys.envOf(environment.getProperty("eaio.env"), environment.getActiveProfiles());
    }

    public Optional<LockHandle> tryLock(Duration ttl, Duration wait, String... keySegments) {
        String key = RedisKeys.of(environment, keySegments);
        if (redisKit == null) {
            log.warn("RedisKit 不可用，跳过分布式锁：key={}", key);
            return Optional.of(() -> {
            });
        }
        String token = UUID.randomUUID().toString();
        long deadline = System.nanoTime() + wait.toNanos();
        while (true) {
            try {
                if (redisKit.setIfAbsent(key, token, ttl)) {
                    return Optional.of(() -> release(key, token));
                }
            } catch (RuntimeException ex) {
                log.warn("Redis 锁不可用，跳过：key={} reason={}", key, ex.getMessage());
                return Optional.of(() -> {
                });
            }
            if (System.nanoTime() >= deadline) {
                return Optional.empty();
            }
            try {
                Thread.sleep(SPIN_INTERVAL_MILLIS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return Optional.empty();
            }
        }
    }

    private void release(String key, String token) {
        try {
            String current = redisKit.get(key, String.class);
            if (token.equals(current)) {
                redisKit.delete(key);
            }
        } catch (RuntimeException ex) {
            log.warn("释放 Redis 锁失败：key={} reason={}", key, ex.getMessage());
        }
    }

    @FunctionalInterface
    public interface LockHandle extends AutoCloseable {
        @Override
        void close();
    }
}
