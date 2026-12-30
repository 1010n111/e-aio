package com.eaio.audit.application;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditWriteFailureWindowTest {

    private ObjectProvider<StringRedisTemplate> provider;
    private StringRedisTemplate redis;
    private ValueOperations<String, String> operations;
    private Environment environment;
    private AuditWriteFailureWindow window;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        provider = mock(ObjectProvider.class);
        redis = mock(StringRedisTemplate.class);
        operations = mock(ValueOperations.class);
        environment = mock(Environment.class);
        when(environment.getProperty("eaio.env")).thenReturn("test");
        when(environment.getActiveProfiles()).thenReturn(new String[0]);
        when(provider.getIfAvailable()).thenReturn(redis);
        when(redis.opsForValue()).thenReturn(operations);
        window = new AuditWriteFailureWindow(provider, environment);
    }

    @AfterEach
    void tearDown() {
        AlertMetrics.setRemoteWindow(null);
    }

    @Test
    void incrementsTotalAndFailureKeysWithExpiry() {
        when(operations.increment(anyString())).thenReturn(1L);

        window.recordRedisWrite(true);
        verify(operations).increment("eaio:test:audit:metrics:write:5:total");
        verify(operations, never()).increment("eaio:test:audit:metrics:write:5:fail");
        verify(redis).expire("eaio:test:audit:metrics:write:5:total", Duration.ofMinutes(6));

        window.recordRedisWrite(false);
        verify(operations).increment("eaio:test:audit:metrics:write:5:fail");
        verify(redis).expire("eaio:test:audit:metrics:write:5:fail", Duration.ofMinutes(6));
    }

    @Test
    void readsFailureRateFromWindowCounters() {
        when(operations.get("eaio:test:audit:metrics:write:5:total")).thenReturn("10");
        when(operations.get("eaio:test:audit:metrics:write:5:fail")).thenReturn("2");

        assertThat(window.redisFailureRate(300)).isEqualTo(0.2d);
    }

    @Test
    void missingCountersReturnNullSoCallerFallsBack() {
        when(operations.get(anyString())).thenReturn(null);
        assertThat(window.redisFailureRate(300)).isNull();
    }

    @Test
    void redisUnavailableReturnsNullAndDoesNotThrow() {
        when(provider.getIfAvailable()).thenThrow(new RuntimeException("redis down"));
        assertThat(window.redisFailureRate(300)).isNull();
        window.recordRedisWrite(true);
    }

    @Test
    void absentTemplateReturnsNull() {
        when(provider.getIfAvailable()).thenReturn(null);
        assertThat(window.redisFailureRate(300)).isNull();
        window.recordRedisWrite(true);
    }

    @Test
    void alertMetricsUsesRedisRateWhenAvailable() {
        when(operations.get("eaio:test:audit:metrics:write:5:total")).thenReturn("4");
        when(operations.get("eaio:test:audit:metrics:write:5:fail")).thenReturn("1");
        AlertMetrics.setRemoteWindow(window);

        assertThat(AlertMetrics.writeFailureRate(300)).isEqualTo(0.25d);
    }

    @Test
    void alertMetricsFallsBackToInProcessSamplesWhenRedisMissing() {
        when(provider.getIfAvailable()).thenReturn(null);
        AlertMetrics.setRemoteWindow(window);
        AlertMetrics.recordWrite(Instant.now(), true);
        AlertMetrics.recordWrite(Instant.now(), true);
        AlertMetrics.recordWrite(Instant.now(), false);
        AlertMetrics.recordWrite(Instant.now(), false);

        assertThat(AlertMetrics.writeFailureRate(300)).isEqualTo(0.5d);
    }

    @Test
    void envPrefixFallsBackToDefaultProfile() {
        Environment emptyEnv = mock(Environment.class);
        when(emptyEnv.getProperty("eaio.env")).thenReturn(null);
        when(emptyEnv.getActiveProfiles()).thenReturn(new String[] {"dev"});
        AuditWriteFailureWindow local = new AuditWriteFailureWindow(provider, emptyEnv);
        when(operations.get("eaio:dev:audit:metrics:write:5:total")).thenReturn("2");
        when(operations.get("eaio:dev:audit:metrics:write:5:fail")).thenReturn("1");

        assertThat(local.redisFailureRate(300)).isEqualTo(0.5d);
    }
}
