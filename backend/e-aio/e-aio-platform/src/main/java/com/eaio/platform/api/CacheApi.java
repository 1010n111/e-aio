package com.eaio.platform.api;

import java.util.Optional;

public interface CacheApi {

    <T> Optional<T> get(CacheKey key, Class<T> type);

    void put(CacheKey key, Object value, int ttlSeconds);

    void evict(CacheKey key);

    void evictByPrefix(CacheRegion region, String keyPrefix);
}
