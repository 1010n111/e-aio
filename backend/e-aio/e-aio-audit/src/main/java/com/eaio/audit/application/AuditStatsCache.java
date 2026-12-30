package com.eaio.audit.application;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.dto.AuditStatsDTO;
import com.eaio.audit.api.dto.AuditStatsQuery;
import com.eaio.audit.domain.ChainHasher;
import com.eaio.common.json.JsonUtils;
import com.eaio.platform.api.CacheApi;
import com.eaio.platform.api.CacheKey;
import com.eaio.platform.api.CacheRegion;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class AuditStatsCache {

    public static final String KEY_PREFIX = "audit:stats:";

    private static final Logger log = LoggerFactory.getLogger(AuditStatsCache.class);

    private final CacheApi cacheApi;
    private final AuditJobSettings settings;

    public AuditStatsCache(CacheApi cacheApi, AuditJobSettings settings) {
        this.cacheApi = cacheApi;
        this.settings = settings;
    }

    public String key(AuditStatsQuery query, List<Long> effectiveOrgIds, Long userId) {
        String canonical = String.join("|",
                String.valueOf(query.from()),
                String.valueOf(query.to()),
                query.groupBy() == null ? "" : query.groupBy().name(),
                sortedLongs(effectiveOrgIds),
                sortedStrings(query.modules()),
                sortedActions(query.actions()),
                String.valueOf(userId));
        return KEY_PREFIX + ChainHasher.sha256Hex(canonical);
    }

    public Optional<List<AuditStatsDTO>> get(AuditStatsQuery query, List<Long> effectiveOrgIds, Long userId) {
        String cacheKey = key(query, effectiveOrgIds, userId);
        try {
            String json = cacheApi.get(new CacheKey(CacheRegion.ALERT_RULE, cacheKey), String.class)
                    .orElse(null);
            if (json == null || json.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(JsonUtils.toList(json, AuditStatsDTO.class));
        } catch (RuntimeException ex) {
            log.warn("审计统计缓存读取失败，回退数据库：key={} reason={}", cacheKey, ex.getMessage());
            return Optional.empty();
        }
    }

    public void put(AuditStatsQuery query, List<Long> effectiveOrgIds, Long userId, List<AuditStatsDTO> rows) {
        String cacheKey = key(query, effectiveOrgIds, userId);
        try {
            cacheApi.put(new CacheKey(CacheRegion.ALERT_RULE, cacheKey), JsonUtils.toJson(rows),
                    settings.statsCacheTtlSeconds());
        } catch (RuntimeException ex) {
            log.warn("审计统计缓存写入失败：key={} reason={}", cacheKey, ex.getMessage());
        }
    }

    private static String sortedLongs(List<Long> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        return values.stream().sorted().map(String::valueOf).collect(Collectors.joining(","));
    }

    private static String sortedStrings(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        return values.stream().sorted(Comparator.naturalOrder()).collect(Collectors.joining(","));
    }

    private static String sortedActions(List<AuditAction> values) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        return values.stream().map(Enum::name).sorted().collect(Collectors.joining(","));
    }
}
