package com.eaio.platform.infrastructure.cache;

import java.util.Optional;

import com.eaio.platform.api.CacheRegion;
import com.eaio.platform.application.cache.CacheManager;
import com.eaio.platform.domain.param.ParamItem;
import org.springframework.stereotype.Component;

@Component
public class ParamL2Cache {

    private static final String ALL_ORGS = "*:";

    private final CacheManager cache;

    public ParamL2Cache(CacheManager cache) {
        this.cache = cache;
    }

    public Optional<ParamItem> get(long orgId, String key) {
        return cache.l2Get(CacheRegion.PARAM, regionKey(orgId, key), ParamItem.class);
    }

    public void put(long orgId, String key, ParamItem row) {
        cache.l2Put(CacheRegion.PARAM, regionKey(orgId, key), row, 0);
    }

    public void evict(String key) {
        cache.l2EvictByPattern(CacheRegion.PARAM, ALL_ORGS + requireKey(key));
    }

    public void evictAll() {
        cache.l2EvictByPattern(CacheRegion.PARAM, "*");
    }

    public boolean tryLock(long orgId, String key) {
        return cache.tryLock(CacheRegion.PARAM, regionKey(orgId, key));
    }

    public ParamItem awaitValue(long orgId, String key, long timeoutMillis) {
        return cache.awaitValue(CacheRegion.PARAM, regionKey(orgId, key), ParamItem.class, timeoutMillis).orElse(null);
    }

    public void unlock(long orgId, String key) {
        cache.unlock(CacheRegion.PARAM, regionKey(orgId, key));
    }

    private static String regionKey(long orgId, String key) {
        return orgId + ":" + requireKey(key);
    }

    private static String requireKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("参数键不得为空（L2 键 = 区域前缀 + orgId:key）");
        }
        return key;
    }
}
