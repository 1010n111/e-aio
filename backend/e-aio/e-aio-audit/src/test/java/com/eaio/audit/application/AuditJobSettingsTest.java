package com.eaio.audit.application;

import com.eaio.audit.config.AuditProperties;
import com.eaio.platform.api.ParamApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuditJobSettingsTest {

    private ParamApi paramApi;
    private AuditProperties properties;
    private AuditJobSettings settings;

    @BeforeEach
    void setUp() {
        paramApi = mock(ParamApi.class);
        properties = new AuditProperties();
        when(paramApi.getString(anyString(), anyString())).thenAnswer(invocation -> invocation.getArgument(1));
        when(paramApi.getInt(anyString(), anyInt())).thenAnswer(invocation -> invocation.getArgument(1));
        when(paramApi.getBool(anyString(), anyBoolean())).thenAnswer(invocation -> invocation.getArgument(1));
        settings = new AuditJobSettings(paramApi, properties);
    }

    @Test
    void defaultsMatchDesignWhenParamMissing() {
        assertThat(settings.chainVerifyCron()).isEqualTo("0 30 2 * * *");
        assertThat(settings.chainVerifyEnabled()).isTrue();
        assertThat(settings.alertEscalateCron()).isEqualTo("0 0 * * * *");
        assertThat(settings.alertEscalateEnabled()).isTrue();
        assertThat(settings.escalateAfterMinutes()).isEqualTo(1440);
        assertThat(settings.archiveVerifyCron()).isEqualTo("0 0 4 * * MON");
        assertThat(settings.archiveVerifyEnabled()).isTrue();
        assertThat(settings.archiveVerifySample()).isEqualTo(10);
        assertThat(settings.archiveEnabled()).isFalse();
        assertThat(settings.onlineMonths()).isEqualTo(12);
        assertThat(settings.writeFailureThreshold()).isEqualTo(0.01);
        assertThat(settings.statsCacheTtlSeconds()).isEqualTo(300);
    }

    @Test
    void paramOverridesWinForCronSwitchThresholdAndSample() {
        when(paramApi.getString("audit.chain.verify.cron", "0 30 2 * * *")).thenReturn("0 15 3 * * *");
        when(paramApi.getBool("audit.chain.verify.enabled", true)).thenReturn(false);
        when(paramApi.getString("audit.alert.escalate.cron", "0 0 * * * *")).thenReturn("0 30 * * * *");
        when(paramApi.getBool("audit.alert.escalate.enabled", true)).thenReturn(false);
        when(paramApi.getInt("audit.alert.escalate-after-minutes", 1440)).thenReturn(60);
        when(paramApi.getString("audit.archive.verify.cron", "0 0 4 * * MON")).thenReturn("0 0 5 * * SUN");
        when(paramApi.getBool("audit.archive.verify.enabled", true)).thenReturn(false);
        when(paramApi.getInt("audit.archive.verify-sample", 10)).thenReturn(25);
        when(paramApi.getBool("audit.archive.enabled", false)).thenReturn(true);
        when(paramApi.getInt("audit.retention.online-months", 12)).thenReturn(24);
        when(paramApi.getString("audit.alert.write-failure-threshold", "0.01")).thenReturn("0.02");
        when(paramApi.getInt("audit.stats.cache-ttl-seconds", 300)).thenReturn(120);

        assertThat(settings.chainVerifyCron()).isEqualTo("0 15 3 * * *");
        assertThat(settings.chainVerifyEnabled()).isFalse();
        assertThat(settings.alertEscalateCron()).isEqualTo("0 30 * * * *");
        assertThat(settings.alertEscalateEnabled()).isFalse();
        assertThat(settings.escalateAfterMinutes()).isEqualTo(60);
        assertThat(settings.archiveVerifyCron()).isEqualTo("0 0 5 * * SUN");
        assertThat(settings.archiveVerifyEnabled()).isFalse();
        assertThat(settings.archiveVerifySample()).isEqualTo(25);
        assertThat(settings.archiveEnabled()).isTrue();
        assertThat(settings.onlineMonths()).isEqualTo(24);
        assertThat(settings.writeFailureThreshold()).isEqualTo(0.02);
        assertThat(settings.statsCacheTtlSeconds()).isEqualTo(120);
    }

    @Test
    void archiveSwitchFallsBackToAuditProperties() {
        properties.getArchive().setEnabled(true);
        assertThat(settings.archiveEnabled()).isTrue();
    }

    @Test
    void paramApiFailureFallsBackToCodeDefaults() {
        when(paramApi.getString(anyString(), anyString())).thenThrow(new RuntimeException("param store down"));
        when(paramApi.getInt(anyString(), anyInt())).thenThrow(new RuntimeException("param store down"));
        when(paramApi.getBool(anyString(), anyBoolean())).thenThrow(new RuntimeException("param store down"));

        assertThat(settings.chainVerifyCron()).isEqualTo("0 30 2 * * *");
        assertThat(settings.chainVerifyEnabled()).isTrue();
        assertThat(settings.escalateAfterMinutes()).isEqualTo(1440);
        assertThat(settings.writeFailureThreshold()).isEqualTo(0.01);
        assertThat(settings.statsCacheTtlSeconds()).isEqualTo(300);
    }

    @Test
    void invalidThresholdValueFallsBackToDefault() {
        when(paramApi.getString("audit.alert.write-failure-threshold", "0.01")).thenReturn("not-a-number");
        assertThat(settings.writeFailureThreshold()).isEqualTo(0.01);
    }

    @Test
    void sampleLimitIsClampedToOne() {
        when(paramApi.getInt("audit.archive.verify-sample", 10)).thenReturn(0);
        assertThat(settings.archiveVerifySample()).isEqualTo(1);
    }
}
