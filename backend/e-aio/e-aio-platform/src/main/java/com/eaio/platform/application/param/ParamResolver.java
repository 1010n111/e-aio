package com.eaio.platform.application.param;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import com.eaio.platform.application.cache.CacheManager;
import com.eaio.platform.domain.param.ParamContext;
import com.eaio.platform.domain.param.ParamItem;
import com.eaio.platform.domain.param.ParamLevel;
import com.eaio.platform.domain.param.ParamOverlayResolver;
import com.eaio.platform.domain.param.ParamValueCipher;
import com.eaio.platform.infrastructure.cache.ParamL2Cache;
import com.eaio.platform.infrastructure.persistence.ParamStore;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class ParamResolver {

    private static final Logger log = LoggerFactory.getLogger(ParamResolver.class);

    private static final long L1_MAX_SIZE = 10_000L;

    private static final String YAML_PREFIX = "eaio.param.";

    private final ParamStore store;
    private final ParamL2Cache l2;
    private final ParamCryptoKeys cryptoKeys;
    private final Environment environment;
    private final Cache<String, ResolvedParam> l1;
    private final boolean l1Enabled;

    public ParamResolver(ParamStore store, ParamL2Cache l2, ParamCryptoKeys cryptoKeys, Environment environment) {
        this.store = store;
        this.l2 = l2;
        this.cryptoKeys = cryptoKeys;
        this.environment = environment;
        this.l1Enabled = environment.getProperty("eaio.cache.local.enabled", Boolean.class, true);
        Duration l1Ttl = Duration.ofSeconds(environment.getProperty("eaio.param.cache-ttl-seconds", Long.class, 60L));
        this.l1 = Caffeine.newBuilder().maximumSize(L1_MAX_SIZE).expireAfterWrite(l1Ttl).build();
    }

    public Optional<ResolvedParam> resolve(String key, ParamContext context) {
        String cacheKey = cacheKey(context, key);
        if (l1Enabled) {
            ResolvedParam hit = l1.getIfPresent(cacheKey);
            if (hit != null) {
                return Optional.of(hit);
            }
        }
        boolean owner = false;
        if (context.userId() == 0L) {
            Optional<ParamItem> cached = l2.get(context.orgId(), key);
            if (cached.isPresent()) {
                return Optional.of(cache(cacheKey, toResolved(cached.get())));
            }
            owner = l2.tryLock(context.orgId(), key);
            if (!owner) {
                ParamItem rebuilt = l2.awaitValue(context.orgId(), key, CacheManager.LOCK_WAIT_MILLIS);
                if (rebuilt != null) {
                    return Optional.of(cache(cacheKey, toResolved(rebuilt)));
                }
            }
        }
        try {
            return load(key, context, cacheKey);
        } finally {
            if (owner) {
                l2.unlock(context.orgId(), key);
            }
        }
    }

    private Optional<ResolvedParam> load(String key, ParamContext context, String cacheKey) {
        List<ParamItem> candidates = store.rowsByKey(key);
        Optional<ParamItem> effective = ParamOverlayResolver.effective(candidates, context);
        if (effective.isPresent()) {
            ParamItem row = effective.get();
            ResolvedParam resolved = toResolved(row);
            if (!ParamLevel.USER.name().equals(row.getParamLevel())) {
                l2.put(context.orgId(), key, row);
            }
            return Optional.of(cache(cacheKey, resolved));
        }
        String yaml = environment.getProperty(YAML_PREFIX + key);
        if (yaml != null) {
            return Optional.of(cache(cacheKey, new ResolvedParam(key, yaml, "YAML", null, true, null)));
        }
        return Optional.empty();
    }

    public ResolvedParam resolveOrDefault(String key, String defaultValue, ParamContext context) {
        return resolve(key, context).orElseGet(() -> ResolvedParam.ofDefault(key, defaultValue));
    }

    public void invalidate(String key) {
        String suffix = ":" + key;
        l1.asMap().keySet().removeIf(cacheKey -> cacheKey.endsWith(suffix));
        l2.evict(key);
        log.debug("参数缓存已失效：key={}", key);
    }

    public void invalidateAll() {
        l1.invalidateAll();
        l2.evictAll();
        log.info("参数缓存已全量失效（L1 + L2）");
    }

    public List<ParamItem> candidates(String key) {
        return store.rowsByKey(key);
    }

    public List<ParamItem> rowsByGroup(String paramGroup) {
        return store.rowsByGroup(paramGroup);
    }

    public List<ParamItem> allRows() {
        return store.allRows();
    }

    private ResolvedParam cache(String cacheKey, ResolvedParam resolved) {
        if (l1Enabled) {
            l1.put(cacheKey, resolved);
        }
        return resolved;
    }

    private static String cacheKey(ParamContext context, String key) {
        return context.orgId() + ":" + context.userId() + ":" + key;
    }

    private ResolvedParam toResolved(ParamItem row) {
        String value = row.isEncrypted()
                ? ParamValueCipher.decrypt(row.getParamValue(), cryptoKeys.key())
                : row.getParamValue();
        return new ResolvedParam(row.getParamKey(), value, "DB", row.getParamLevel(), row.isHotReload(), row);
    }
}
