package com.eaio.platform.application.cache;

import java.util.Optional;

import com.eaio.platform.api.CacheApi;
import com.eaio.platform.api.CacheKey;
import com.eaio.platform.api.CacheRegion;
import org.springframework.stereotype.Component;

@Component
public class CacheApiImpl implements CacheApi {

    private final CacheManager cache;

    public CacheApiImpl(CacheManager cache) {
        this.cache = cache;
    }

    @Override
    public <T> Optional<T> get(CacheKey key, Class<T> type) {
        return cache.get(key, type);
    }

    @Override
    public void put(CacheKey key, Object value, int ttlSeconds) {
        cache.put(key, value, ttlSeconds);
    }

    @Override
    public void evict(CacheKey key) {
        cache.evict(key);
    }

    @Override
    public void evictByPrefix(CacheRegion region, String keyPrefix) {
        cache.evictByPrefix(region, keyPrefix);
    }
}
