package com.eaio.platform.infrastructure.cache;

import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;

import com.eaio.platform.api.CacheRegion;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class CaffeineRegionCache {

    private static final long MAX_SIZE_PER_REGION = 10_000L;

    private final Map<CacheRegion, Cache<String, Entry>> caches = new EnumMap<>(CacheRegion.class);

    private final boolean enabled;

    public CaffeineRegionCache(Environment environment) {
        this.enabled = environment.getProperty("eaio.cache.local.enabled", Boolean.class, true);
        for (CacheRegion region : CacheRegion.values()) {
            caches.put(region, Caffeine.newBuilder()
                    .maximumSize(MAX_SIZE_PER_REGION)
                    .expireAfter(new EntryExpiry())
                    .build());
        }
    }

    public boolean enabled() {
        return enabled;
    }

    public Object get(CacheRegion region, String key) {
        if (!enabled) {
            return null;
        }
        Entry entry = caches.get(region).getIfPresent(key);
        return entry == null ? null : entry.value();
    }

    public void put(CacheRegion region, String key, Object value, Duration ttl) {
        if (!enabled) {
            return;
        }
        caches.get(region).put(key, new Entry(value, ttl));
    }

    public void evict(CacheRegion region, String key) {
        caches.get(region).invalidate(key);
    }

    public void evictByPrefix(CacheRegion region, String keyPrefix) {
        if (keyPrefix == null || keyPrefix.isEmpty()) {
            caches.get(region).invalidateAll();
            return;
        }
        caches.get(region).asMap().keySet().removeIf(key -> key.startsWith(keyPrefix));
    }

    public Duration expiresAfter(CacheRegion region, String key) {
        return caches.get(region).policy().expireVariably()
                .flatMap(variable -> variable.getExpiresAfter(key))
                .orElse(null);
    }

    private record Entry(Object value, Duration ttl) {
    }

    private static final class EntryExpiry implements Expiry<String, Entry> {

        @Override
        public long expireAfterCreate(String key, Entry entry, long currentTime) {
            return entry.ttl().toNanos();
        }

        @Override
        public long expireAfterUpdate(String key, Entry entry, long currentTime, long currentDuration) {
            return entry.ttl().toNanos();
        }

        @Override
        public long expireAfterRead(String key, Entry entry, long currentTime, long currentDuration) {
            return currentDuration;
        }
    }
}
