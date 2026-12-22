package com.eaio.platform.api;

import java.util.Optional;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.redis.RedisKeys;

public enum CacheRegion {

    PARAM("param", "eaio:{env}:platform:param:", 60, 1800, false),

    DICT("dict", "eaio:{env}:platform:dict:items:", 60, 1800, true),

    NOTIFY_TEMPLATE("notify_template", "eaio:{env}:platform:notifyTemplate:", 60, 1800, true),

    FILE_META("file_meta", "eaio:{env}:platform:file:meta:", 30, 300, true),

    ALERT_RULE("alert_rule", "eaio:{env}:platform:alertRule:", 60, 600, false);

    private static final String ENV_PLACEHOLDER = "{env}";

    private static final String ROOT_HEAD = RedisKeys.ROOT + ":" + ENV_PLACEHOLDER + ":";

    private final String code;

    private final String keyPrefix;

    private final int l1TtlSeconds;

    private final int l2TtlSeconds;

    private final boolean nullCaching;

    CacheRegion(String code, String keyPrefix, int l1TtlSeconds, int l2TtlSeconds, boolean nullCaching) {
        this.code = code;
        this.keyPrefix = keyPrefix;
        this.l1TtlSeconds = l1TtlSeconds;
        this.l2TtlSeconds = l2TtlSeconds;
        this.nullCaching = nullCaching;
    }

    public String code() {
        return code;
    }

    public String keyPrefix() {
        return keyPrefix;
    }

    public int l1TtlSeconds() {
        return l1TtlSeconds;
    }

    public int l2TtlSeconds() {
        return l2TtlSeconds;
    }

    public boolean nullCaching() {
        return nullCaching;
    }

    public String prefix(String env) {
        if (env == null || env.isBlank()) {
            throw new IllegalArgumentException("缓存键的 env 段不得为空（P1-2 册 3.8）");
        }
        return keyPrefix.replace(ENV_PLACEHOLDER, env);
    }

    public String relativePrefix() {
        return keyPrefix.substring(ROOT_HEAD.length());
    }

    public String redisKey(String env, String key) {
        return prefix(env) + key;
    }

    public String nullKey(String env, String key) {
        return RedisKeys.of(env, "platform", "cache", "null", code, key);
    }

    public String nullPrefix(String env) {
        return RedisKeys.of(env, "platform", "cache", "null", code) + ":";
    }

    public String lockKey(String env, String key) {
        return RedisKeys.of(env, "platform", "lock", "cache", code, key);
    }

    public static Optional<CacheRegion> of(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        String normalized = text.trim();
        for (CacheRegion region : values()) {
            if (normalized.equals(region.code) || normalized.equalsIgnoreCase(region.name())) {
                return Optional.of(region);
            }
        }
        return Optional.empty();
    }

    public static CacheRegion requireRegistered(String text) {
        return of(text).orElseThrow(() -> new BusinessException(PlatformErrorCode.CACHE_REGION_UNKNOWN,
                "未登记的缓存区：" + text + "（可用：" + registeredCodes() + "）"));
    }

    public static String registeredCodes() {
        StringBuilder codes = new StringBuilder();
        for (CacheRegion region : values()) {
            if (codes.length() > 0) {
                codes.append('/');
            }
            codes.append(region.code);
        }
        return codes.toString();
    }

    public static void requirePlainKey(String key) {
        if (key.startsWith(RedisKeys.ROOT + ":")) {
            throw new IllegalArgumentException("缓存键不得是完整的 Redis 键（不含 env 与区域前缀）：key=" + key);
        }
        for (CacheRegion region : values()) {
            if (key.startsWith(region.relativePrefix())) {
                throw new IllegalArgumentException("缓存键不得自带区域前缀 " + region.relativePrefix()
                        + "（前缀由 CacheRegion 提供）：region=" + region.code + "，key=" + key);
            }
        }
    }
}
