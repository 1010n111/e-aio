package com.eaio.platform.application.cache;

import com.eaio.common.json.JsonUtils;
import com.eaio.platform.api.CacheKey;
import com.eaio.platform.api.CacheRegion;
import com.eaio.platform.infrastructure.cache.CacheInvalidationPublisher;
import com.eaio.platform.infrastructure.cache.CaffeineRegionCache;
import com.eaio.platform.infrastructure.cache.RedisRegionCache;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class CacheManager {

  private static final Logger log = LoggerFactory.getLogger(CacheManager.class);

  public static final int MAX_VALUE_BYTES = 64 * 1024;

  private static final Duration LOCK_TTL = Duration.ofSeconds(10);

  public static final long LOCK_WAIT_MILLIS = 1000L;

  static final long LOCK_POLL_MILLIS = 50L;

  static final double JITTER_MIN = 0.9;

  static final double JITTER_SPAN = 0.2;

  private static final String NULL_TTL_PROPERTY = "eaio.cache.null-ttl-seconds";

  private static final String L2_TTL_PREFIX = "eaio.cache.";

  private static final String L2_TTL_FALLBACK = "eaio.cache.redis.ttl-seconds";

  private final CaffeineRegionCache l1;

  private final RedisRegionCache l2;

  private final CacheInvalidationPublisher publisher;

  private final Environment environment;

  private final String env;

  private final Map<CacheRegion, AtomicLong> rebuilds = new EnumMap<>(CacheRegion.class);
  private final AtomicLong cacheHits = new AtomicLong();
  private final AtomicLong cacheMisses = new AtomicLong();

  public CacheManager(
      CaffeineRegionCache l1,
      RedisRegionCache l2,
      CacheInvalidationPublisher publisher,
      Environment environment) {
    this.l1 = l1;
    this.l2 = l2;
    this.publisher = publisher;
    this.environment = environment;
    this.env = l2.env();
    for (CacheRegion region : CacheRegion.values()) {
      rebuilds.put(region, new AtomicLong());
    }
  }


  public <T> Optional<T> get(CacheKey key, Class<T> type) {
    Object local = l1.get(key.region(), key.key());
    if (local != null) {
      cacheHits.incrementAndGet();
      return Optional.of(type.cast(local));
    }
    Optional<T> remote = l2.get(key.region(), key.key(), type);
    if (remote.isPresent()) {
      cacheHits.incrementAndGet();
    } else {
      cacheMisses.incrementAndGet();
    }
    return remote;
  }

  public void put(CacheKey key, Object value, int ttlSeconds) {
    if (rejected(key.region(), key.key(), value)) {
      return;
    }
    l2.put(key.region(), key.key(), value, jittered(l2Ttl(key.region(), ttlSeconds)));
    l1.put(key.region(), key.key(), value, l1Ttl(key.region(), ttlSeconds));
  }

  public void evict(CacheKey key) {
    l1.evict(key.region(), key.key());
    l2.delete(key.region(), key.key());
    publisher.publishKey(key.region(), key.key());
  }

  public void evictByPrefix(CacheRegion region, String keyPrefix) {
    if (keyPrefix == null) {
      throw new IllegalArgumentException("缓存键前缀不得为空（空串表示该区域全量失效）：region=" + region.code());
    }
    CacheRegion.requirePlainKey(keyPrefix);
    clearLocalByPrefix(region, keyPrefix);
    l2EvictByPrefix(region, keyPrefix);
    publisher.publishPrefix(region, keyPrefix);
  }


  public void clearLocal(CacheKey key) {
    l1.evict(key.region(), key.key());
  }

  public void clearLocalByPrefix(CacheRegion region, String keyPrefix) {
    l1.evictByPrefix(region, keyPrefix == null ? "" : keyPrefix);
  }


  public <T> Optional<T> l2Get(CacheRegion region, String key, Class<T> type) {
    return l2.get(region, key, type);
  }

  public void l2Put(CacheRegion region, String key, Object value, int ttlSeconds) {
    if (rejected(region, key, value)) {
      return;
    }
    l2.put(region, key, value, jittered(l2Ttl(region, ttlSeconds)));
  }

  public void l2Evict(CacheRegion region, String key) {
    l2.delete(region, key);
  }

  public void l2EvictByPrefix(CacheRegion region, String keyPrefix) {
    l2EvictByPattern(region, keyPrefix + "*");
  }

  public void l2EvictByPattern(CacheRegion region, String patternSuffix) {
    l2.deleteByPattern(region.prefix(env) + patternSuffix);
    l2.deleteByPattern(region.nullPrefix(env) + patternSuffix);
  }

  public boolean isAbsent(CacheRegion region, String key) {
    return l2.isAbsent(region, key);
  }

  public void markAbsent(CacheRegion region, String key) {
    if (!region.nullCaching()) {
      return;
    }
    l2.markAbsent(
        region,
        key,
        Duration.ofSeconds(environment.getProperty(NULL_TTL_PROPERTY, Long.class, 60L)));
  }

  public boolean tryLock(CacheRegion region, String key) {
    boolean acquired = l2.tryLock(region, key, LOCK_TTL);
    if (acquired) {
      rebuilds.get(region).incrementAndGet();
    }
    return acquired;
  }

  public <T> Optional<T> awaitValue(
      CacheRegion region, String key, Class<T> type, long timeoutMillis) {
    long deadline = System.currentTimeMillis() + Math.max(0L, timeoutMillis);
    while (true) {
      Optional<T> value = l2.get(region, key, type);
      if (value.isPresent() || l2.isAbsent(region, key) || System.currentTimeMillis() >= deadline) {
        return value;
      }
      try {
        Thread.sleep(LOCK_POLL_MILLIS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return Optional.empty();
      }
    }
  }

  public void unlock(CacheRegion region, String key) {
    l2.unlock(region, key);
  }


  public String redisKey(CacheRegion region, String key) {
    return region.redisKey(env, key);
  }

  public Duration l2Ttl(CacheRegion region, int ttlSeconds) {
    if (ttlSeconds > 0) {
      return Duration.ofSeconds(ttlSeconds);
    }
    Long perRegion =
        environment.getProperty(L2_TTL_PREFIX + kebab(region) + ".l2-ttl-seconds", Long.class);
    if (perRegion != null && perRegion > 0) {
      return Duration.ofSeconds(perRegion);
    }
    Long global = environment.getProperty(L2_TTL_FALLBACK, Long.class);
    if (global != null && global > 0) {
      return Duration.ofSeconds(global);
    }
    return Duration.ofSeconds(region.l2TtlSeconds());
  }

  public long opErrorCount() {
    return l2.opErrorCount();
  }

  public long rebuildCount(CacheRegion region) {
    return rebuilds.get(region).get();
  }

  public long cacheHitCount() {
    return cacheHits.get();
  }

  public long cacheMissCount() {
    return cacheMisses.get();
  }

  public double cacheHitRate() {
    long total = cacheHits.get() + cacheMisses.get();
    return total == 0 ? 1D : (double) cacheHits.get() / total;
  }

  static Duration jittered(Duration base) {
    double factor = JITTER_MIN + ThreadLocalRandom.current().nextDouble() * JITTER_SPAN;
    return Duration.ofMillis(Math.max(1L, (long) (base.toMillis() * factor)));
  }

  private static Duration l1Ttl(CacheRegion region, int ttlSeconds) {
    if (ttlSeconds <= 0) {
      return Duration.ofSeconds(region.l1TtlSeconds());
    }
    return Duration.ofSeconds(Math.min(ttlSeconds, region.l1TtlSeconds()));
  }

  private static String kebab(CacheRegion region) {
    return region.code().replace('_', '-');
  }

  private static boolean rejected(CacheRegion region, String key, Object value) {
    if (value == null) {
      log.warn("缓存值为 null，拒绝入缓存（空值请用空值占位表达）：region={}，key={}", region.code(), key);
      return true;
    }
    int bytes = JsonUtils.toJson(value).getBytes(StandardCharsets.UTF_8).length;
    if (bytes <= MAX_VALUE_BYTES) {
      return false;
    }
    log.warn(
        "缓存值序列化后 {} 字节，超过 {} 字节上限，拒绝入缓存（3.6.4：业务仍返回正确结果）：region={}，key={}",
        bytes,
        MAX_VALUE_BYTES,
        region.code(),
        key);
    return true;
  }
}
