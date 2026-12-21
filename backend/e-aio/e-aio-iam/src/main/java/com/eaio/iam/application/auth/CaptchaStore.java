package com.eaio.iam.application.auth;

import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class CaptchaStore {

    private static final Duration TTL = Duration.ofSeconds(120);
    private static final Map<String, Entry> STORE = new ConcurrentHashMap<>();

    private CaptchaStore() {
    }

    public static void put(String captchaId, String code) {
        Instant now = Instant.now();
        STORE.entrySet().removeIf(e -> e.getValue().expiresAt().isBefore(now));
        STORE.put(captchaId, new Entry(code, now.plus(TTL)));
    }

    public static boolean verifyAndConsume(String captchaId, String code) {
        if (captchaId == null || captchaId.isBlank() || code == null || code.isBlank()) {
            return false;
        }
        Entry entry = STORE.remove(captchaId);
        if (entry == null || entry.expiresAt().isBefore(Instant.now())) {
            return false;
        }
        return MessageDigest.isEqual(entry.code().getBytes(StandardCharsets.UTF_8),
                code.trim().getBytes(StandardCharsets.UTF_8));
    }

    private record Entry(String code, Instant expiresAt) {
    }
}
