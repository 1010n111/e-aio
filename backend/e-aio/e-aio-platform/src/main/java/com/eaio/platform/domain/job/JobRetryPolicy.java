package com.eaio.platform.domain.job;

import java.time.Duration;
import java.time.Instant;

public final class JobRetryPolicy {

    public static final Duration MAX_BACKOFF = Duration.ofMinutes(30);

    public static final int MAX_RETRY_LIMIT = 10;

    private JobRetryPolicy() {
    }

    public static boolean canRetry(int attempt, int retryMax) {
        return retryMax > 0 && attempt <= retryMax;
    }

    public static Instant nextRetryAt(Instant now, int backoffSeconds, int attempt) {
        return now.plus(backoff(backoffSeconds, attempt));
    }

    public static Duration backoff(int backoffSeconds, int attempt) {
        if (backoffSeconds <= 0) {
            return Duration.ZERO;
        }
        int exponent = Math.max(0, attempt - 1);
        long multiplier = exponent >= 11 ? Long.MAX_VALUE : 1L << exponent;
        long capped = MAX_BACKOFF.toSeconds() / backoffSeconds;
        if (multiplier >= Math.max(1L, capped)) {
            return MAX_BACKOFF;
        }
        Duration candidate = Duration.ofSeconds((long) backoffSeconds * multiplier);
        return candidate.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : candidate;
    }
}
