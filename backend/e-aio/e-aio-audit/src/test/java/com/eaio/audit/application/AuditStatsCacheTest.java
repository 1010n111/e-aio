package com.eaio.audit.application;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditStatsGroup;
import com.eaio.audit.api.dto.AuditStatsDTO;
import com.eaio.audit.api.dto.AuditStatsQuery;
import com.eaio.platform.api.CacheApi;
import com.eaio.platform.api.CacheKey;
import com.eaio.platform.api.CacheRegion;
import com.eaio.common.json.JsonUtils;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditStatsCacheTest {

    private CacheApi cacheApi;
    private AuditJobSettings settings;
    private AuditStatsCache cache;

    private final AuditStatsQuery query = new AuditStatsQuery(
            Instant.parse("2026-12-01T00:00:00Z"),
            Instant.parse("2026-12-30T00:00:00Z"),
            AuditStatsGroup.DAY, List.of(10L), List.of("iam"), List.of(AuditAction.LOGIN));

    @BeforeEach
    void setUp() {
        cacheApi = mock(CacheApi.class);
        settings = mock(AuditJobSettings.class);
        when(settings.statsCacheTtlSeconds()).thenReturn(300);
        cache = new AuditStatsCache(cacheApi, settings);
    }

    @Test
    void keyUsesAuditStatsPrefixAndStableHash() {
        String first = cache.key(query, List.of(10L), 7L);
        String second = cache.key(query, List.of(10L), 7L);

        assertThat(first).startsWith("audit:stats:").hasSize("audit:stats:".length() + 64);
        assertThat(second).isEqualTo(first);
    }

    @Test
    void keyChangesWhenScopeOrQueryChanges() {
        String base = cache.key(query, List.of(10L), 7L);

        assertThat(cache.key(query, List.of(11L), 7L)).isNotEqualTo(base);
        assertThat(cache.key(query, List.of(10L), 8L)).isNotEqualTo(base);
        AuditStatsQuery other = new AuditStatsQuery(query.from(), query.to(), AuditStatsGroup.MODULE,
                query.orgIds(), query.modules(), query.actions());
        assertThat(cache.key(other, List.of(10L), 7L)).isNotEqualTo(base);
    }

    @Test
    void getMissReturnsEmptyWithoutParsing() {
        when(cacheApi.get(any(CacheKey.class), eq(String.class))).thenReturn(java.util.Optional.empty());

        assertThat(cache.get(query, List.of(10L), 7L)).isEmpty();
    }

    @Test
    void getHitDeserializesRows() {
        List<AuditStatsDTO> rows = List.of(new AuditStatsDTO("2026-12-29", 12L, 1L));
        when(cacheApi.get(any(CacheKey.class), eq(String.class)))
                .thenReturn(java.util.Optional.of(JsonUtils.toJson(rows)));

        assertThat(cache.get(query, List.of(10L), 7L)).hasValue(rows);
    }

    @Test
    void putStoresJsonWithFiveMinuteTtlAndScopedKey() {
        List<AuditStatsDTO> rows = List.of(new AuditStatsDTO("2026-12-29", 12L, 1L));

        cache.put(query, List.of(10L), 7L, rows);

        ArgumentCaptor<CacheKey> keyCaptor = ArgumentCaptor.forClass(CacheKey.class);
        verify(cacheApi).put(keyCaptor.capture(), eq(JsonUtils.toJson(rows)), eq(300));
        assertThat(keyCaptor.getValue().region()).isEqualTo(CacheRegion.ALERT_RULE);
        assertThat(keyCaptor.getValue().key()).startsWith("audit:stats:");
    }

    @Test
    void cacheApiFailureFallsBackToDatabasePath() {
        when(cacheApi.get(any(CacheKey.class), eq(String.class)))
                .thenThrow(new RuntimeException("redis down"));
        assertThat(cache.get(query, List.of(10L), 7L)).isEmpty();

        org.mockito.Mockito.doThrow(new RuntimeException("redis down"))
                .when(cacheApi).put(any(CacheKey.class), any(), org.mockito.ArgumentMatchers.anyInt());
        assertThatCode(() -> cache.put(query, List.of(10L), 7L, List.of())).doesNotThrowAnyException();
        verify(cacheApi, never()).evictByPrefix(any(), any());
    }
}
