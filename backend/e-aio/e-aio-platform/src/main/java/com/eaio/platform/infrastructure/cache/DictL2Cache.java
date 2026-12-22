package com.eaio.platform.infrastructure.cache;

import java.util.List;
import java.util.Optional;

import com.eaio.platform.api.CacheRegion;
import com.eaio.platform.application.cache.CacheManager;
import com.eaio.platform.domain.dict.DictItem;
import org.springframework.stereotype.Component;

@Component
public class DictL2Cache {

    private final CacheManager cache;

    public DictL2Cache(CacheManager cache) {
        this.cache = cache;
    }

    public Optional<List<DictItem>> get(String typeCode) {
        return items(cache.l2Get(CacheRegion.DICT, regionKey(typeCode), Payload.class));
    }

    public void put(String typeCode, List<DictItem> items) {
        cache.l2Put(CacheRegion.DICT, regionKey(typeCode), new Payload(items), 0);
    }

    public void evict(String typeCode) {
        cache.l2Evict(CacheRegion.DICT, regionKey(typeCode));
    }

    public void evictAll() {
        cache.l2EvictByPrefix(CacheRegion.DICT, "");
    }

    public boolean isAbsent(String typeCode) {
        return cache.isAbsent(CacheRegion.DICT, regionKey(typeCode));
    }

    public void markAbsent(String typeCode) {
        cache.markAbsent(CacheRegion.DICT, regionKey(typeCode));
    }

    public boolean tryLock(String typeCode) {
        return cache.tryLock(CacheRegion.DICT, regionKey(typeCode));
    }

    public List<DictItem> awaitValue(String typeCode, long timeoutMillis) {
        return items(cache.awaitValue(CacheRegion.DICT, regionKey(typeCode), Payload.class, timeoutMillis))
                .orElse(List.of());
    }

    public void unlock(String typeCode) {
        cache.unlock(CacheRegion.DICT, regionKey(typeCode));
    }

    String keyOf(String typeCode) {
        return cache.redisKey(CacheRegion.DICT, regionKey(typeCode));
    }

    private static String regionKey(String typeCode) {
        if (typeCode == null || typeCode.isBlank()) {
            throw new IllegalArgumentException("字典类型编码不得为空（L2 键 = 区域前缀 + typeCode）");
        }
        return typeCode;
    }

    public record Payload(List<DictItem> items) {
    }

    private static Optional<List<DictItem>> items(Optional<Payload> payload) {
        return payload.map(Payload::items).filter(items -> items != null);
    }
}
