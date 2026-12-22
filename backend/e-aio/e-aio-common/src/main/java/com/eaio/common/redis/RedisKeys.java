package com.eaio.common.redis;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class RedisKeys {

    public static final String ROOT = "eaio";

    private static final char SEPARATOR = ':';

    private RedisKeys() {
    }

    public static String of(String env, String... segments) {
        StringBuilder key = new StringBuilder(ROOT).append(SEPARATOR).append(require(env, "env"));
        if (segments != null) {
            for (String segment : segments) {
                key.append(SEPARATOR).append(require(segment, "segment"));
            }
        }
        return key.toString();
    }

    public static String idempotency(String env, String uri, String idempotencyKey) {
        String material = require(uri, "uri") + require(idempotencyKey, "idempotencyKey");
        return of(env, "idem", sha256(material));
    }

    public static String envOf(String configuredEnv, String[] activeProfiles) {
        if (configuredEnv != null && !configuredEnv.isBlank()) {
            return configuredEnv.trim();
        }
        if (activeProfiles != null && activeProfiles.length > 0
                && activeProfiles[0] != null && !activeProfiles[0].isBlank()) {
            return activeProfiles[0];
        }
        return "default";
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JVM 缺少 SHA-256 实现", e);
        }
    }

    private static String require(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Redis 键的 " + name + " 不得为空（键由 RedisKeys 唯一构造）");
        }
        return value;
    }
}
