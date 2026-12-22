package com.eaio.platform.infrastructure.cache;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import com.eaio.common.redis.RedisKit;
import com.eaio.common.redis.RedisUnavailableException;
import com.eaio.platform.api.CacheRegion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class RedisRegionCache {

    private static final Logger log = LoggerFactory.getLogger(RedisRegionCache.class);

    private static final String LOCK_VALUE = "1";

    private static final String NULL_VALUE = "NULL";

    private static final int SCAN_BATCH = 500;

    private final ObjectProvider<RedisKit> redisKit;

    private final ObjectProvider<StringRedisTemplate> redisTemplates;

    private final String env;

    private final AtomicLong opErrors = new AtomicLong();

    public RedisRegionCache(ObjectProvider<RedisKit> redisKit, ObjectProvider<StringRedisTemplate> redisTemplates,
            Environment environment) {
        this.redisKit = redisKit;
        this.redisTemplates = redisTemplates;
        this.env = CacheEnv.of(environment);
    }

    public String env() {
        return env;
    }

    public <T> Optional<T> get(CacheRegion region, String key, Class<T> type) {
        RedisKit kit = redisKit.getIfAvailable();
        if (kit == null) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(kit.get(region.redisKey(env, key), type));
        } catch (RedisUnavailableException e) {
            opError("get", region, e);
            return Optional.empty();
        }
    }

    public void put(CacheRegion region, String key, Object value, Duration ttl) {
        RedisKit kit = redisKit.getIfAvailable();
        if (kit == null) {
            return;
        }
        try {
            kit.set(region.redisKey(env, key), value, ttl);
        } catch (RedisUnavailableException e) {
            opError("put", region, e);
        }
    }

    public void delete(CacheRegion region, String key) {
        deleteKey(region.redisKey(env, key), region);
        deleteKey(region.nullKey(env, key), region);
    }

    public boolean isAbsent(CacheRegion region, String key) {
        RedisKit kit = redisKit.getIfAvailable();
        if (kit == null) {
            return false;
        }
        try {
            return kit.get(region.nullKey(env, key), String.class) != null;
        } catch (RedisUnavailableException e) {
            opError("null-get", region, e);
            return false;
        }
    }

    public void markAbsent(CacheRegion region, String key, Duration ttl) {
        RedisKit kit = redisKit.getIfAvailable();
        if (kit == null) {
            return;
        }
        try {
            kit.set(region.nullKey(env, key), NULL_VALUE, ttl);
        } catch (RedisUnavailableException e) {
            opError("null-put", region, e);
        }
    }

    public boolean tryLock(CacheRegion region, String key, Duration ttl) {
        RedisKit kit = redisKit.getIfAvailable();
        if (kit == null) {
            return true;
        }
        try {
            return kit.setIfAbsent(region.lockKey(env, key), LOCK_VALUE, ttl);
        } catch (RedisUnavailableException e) {
            log.warn("互斥重建锁不可用，{} 直接回源（3.6.3：Redis 不可用时读路径仍要可用）：key={}",
                    region.code(), key);
            opError("lock", region, e);
            return true;
        }
    }

    public void unlock(CacheRegion region, String key) {
        RedisKit kit = redisKit.getIfAvailable();
        if (kit == null) {
            return;
        }
        try {
            kit.delete(region.lockKey(env, key));
        } catch (RedisUnavailableException e) {
            opError("unlock", region, e);
        }
    }

    public void deleteByPattern(String pattern) {
        StringRedisTemplate template = redisTemplates.getIfAvailable();
        if (template == null) {
            return;
        }
        try (Cursor<String> cursor = template.scan(ScanOptions.scanOptions().match(pattern).count(SCAN_BATCH).build())) {
            List<String> batch = new ArrayList<>();
            while (cursor.hasNext()) {
                batch.add(cursor.next());
                if (batch.size() >= SCAN_BATCH) {
                    template.delete(batch);
                    batch.clear();
                }
            }
            if (!batch.isEmpty()) {
                template.delete(batch);
            }
        } catch (RuntimeException e) {
            opErrors.incrementAndGet();
            log.error("L2 前缀失效失败（pattern={}）：{}；L2 靠 TTL 兜底", pattern, e.getMessage());
        }
    }

    public long opErrorCount() {
        return opErrors.get();
    }

    private void deleteKey(String key, CacheRegion region) {
        RedisKit kit = redisKit.getIfAvailable();
        if (kit == null) {
            return;
        }
        try {
            kit.delete(key);
        } catch (RedisUnavailableException e) {
            opError("evict", region, e);
        }
    }

    private void opError(String op, CacheRegion region, RedisUnavailableException e) {
        opErrors.incrementAndGet();
        log.error("缓存操作失败（3.6.3：只记错误不抛，读路径回源）：op={}，region={}，原因={}", op, region.code(),
                e.getMessage());
    }
}
