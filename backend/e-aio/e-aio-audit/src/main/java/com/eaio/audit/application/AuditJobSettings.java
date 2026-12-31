package com.eaio.audit.application;

import com.eaio.audit.config.AuditProperties;
import com.eaio.platform.api.ParamApi;
import org.springframework.stereotype.Component;

@Component
public class AuditJobSettings {

    public static final String KEY_CHAIN_VERIFY_CRON = "audit.chain.verify.cron";
    public static final String KEY_CHAIN_VERIFY_ENABLED = "audit.chain.verify.enabled";
    public static final String KEY_ALERT_ESCALATE_CRON = "audit.alert.escalate.cron";
    public static final String KEY_ALERT_ESCALATE_ENABLED = "audit.alert.escalate.enabled";
    public static final String KEY_ESCALATE_AFTER_MINUTES = "audit.alert.escalate-after-minutes";
    public static final String KEY_ARCHIVE_VERIFY_CRON = "audit.archive.verify.cron";
    public static final String KEY_ARCHIVE_VERIFY_ENABLED = "audit.archive.verify.enabled";
    public static final String KEY_ARCHIVE_VERIFY_SAMPLE = "audit.archive.verify-sample";
    public static final String KEY_ARCHIVE_ENABLED = "audit.archive.enabled";
    public static final String KEY_ONLINE_MONTHS = "audit.retention.online-months";
    public static final String KEY_LOGIN_LOG_RETENTION_DAYS = "audit.retention.login-log-days";
    public static final String KEY_WRITE_FAILURE_THRESHOLD = "audit.alert.write-failure-threshold";
    public static final String KEY_STATS_CACHE_TTL_SECONDS = "audit.stats.cache-ttl-seconds";

    public static final String DEFAULT_CHAIN_VERIFY_CRON = "0 30 2 * * *";
    public static final String DEFAULT_ALERT_ESCALATE_CRON = "0 0 * * * *";
    public static final String DEFAULT_ARCHIVE_VERIFY_CRON = "0 0 4 * * MON";
    public static final int DEFAULT_ESCALATE_AFTER_MINUTES = 1440;
    public static final int DEFAULT_ARCHIVE_VERIFY_SAMPLE = 10;
    public static final int DEFAULT_LOGIN_LOG_RETENTION_DAYS = 180;
    public static final int DEFAULT_STATS_CACHE_TTL_SECONDS = 300;
    public static final double DEFAULT_WRITE_FAILURE_THRESHOLD = 0.01d;

    private final ParamApi paramApi;
    private final AuditProperties properties;

    public AuditJobSettings(ParamApi paramApi, AuditProperties properties) {
        this.paramApi = paramApi;
        this.properties = properties;
    }

    public String chainVerifyCron() {
        return string(KEY_CHAIN_VERIFY_CRON, DEFAULT_CHAIN_VERIFY_CRON);
    }

    public boolean chainVerifyEnabled() {
        return bool(KEY_CHAIN_VERIFY_ENABLED, true);
    }

    public String alertEscalateCron() {
        return string(KEY_ALERT_ESCALATE_CRON, DEFAULT_ALERT_ESCALATE_CRON);
    }

    public boolean alertEscalateEnabled() {
        return bool(KEY_ALERT_ESCALATE_ENABLED, true);
    }

    public int escalateAfterMinutes() {
        return positiveInt(KEY_ESCALATE_AFTER_MINUTES, DEFAULT_ESCALATE_AFTER_MINUTES);
    }

    public String archiveVerifyCron() {
        return string(KEY_ARCHIVE_VERIFY_CRON, DEFAULT_ARCHIVE_VERIFY_CRON);
    }

    public boolean archiveVerifyEnabled() {
        return bool(KEY_ARCHIVE_VERIFY_ENABLED, true);
    }

    public int archiveVerifySample() {
        try {
            return Math.max(1, paramApi.getInt(KEY_ARCHIVE_VERIFY_SAMPLE, DEFAULT_ARCHIVE_VERIFY_SAMPLE));
        } catch (RuntimeException ex) {
            return DEFAULT_ARCHIVE_VERIFY_SAMPLE;
        }
    }

    public boolean archiveEnabled() {
        return bool(KEY_ARCHIVE_ENABLED, properties.getArchive().isEnabled());
    }

    public int onlineMonths() {
        Integer fallback = properties.getRetention().getOnlineMonths();
        return positiveInt(KEY_ONLINE_MONTHS, fallback == null ? 12 : fallback);
    }

    public int loginLogRetentionDays() {
        Integer fallback = properties.getRetention().getLoginLogDays();
        return positiveInt(KEY_LOGIN_LOG_RETENTION_DAYS,
                fallback == null ? DEFAULT_LOGIN_LOG_RETENTION_DAYS : fallback);
    }

    public double writeFailureThreshold() {
        String raw = string(KEY_WRITE_FAILURE_THRESHOLD, String.valueOf(DEFAULT_WRITE_FAILURE_THRESHOLD));
        try {
            double value = Double.parseDouble(raw);
            return Double.isFinite(value) && value > 0d && value <= 1d ? value : DEFAULT_WRITE_FAILURE_THRESHOLD;
        } catch (NumberFormatException ex) {
            return DEFAULT_WRITE_FAILURE_THRESHOLD;
        }
    }

    public int statsCacheTtlSeconds() {
        return positiveInt(KEY_STATS_CACHE_TTL_SECONDS, DEFAULT_STATS_CACHE_TTL_SECONDS);
    }

    private String string(String key, String fallback) {
        try {
            return paramApi.getString(key, fallback);
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    private boolean bool(String key, boolean fallback) {
        try {
            return paramApi.getBool(key, fallback);
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    private int positiveInt(String key, int fallback) {
        try {
            int value = paramApi.getInt(key, fallback);
            return value > 0 ? value : fallback;
        } catch (RuntimeException ex) {
            return fallback;
        }
    }
}
