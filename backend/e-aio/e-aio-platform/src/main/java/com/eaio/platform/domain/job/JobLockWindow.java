package com.eaio.platform.domain.job;

import java.time.Duration;
import java.time.Instant;

public final class JobLockWindow {

    public static final String JOB_LOCK_PREFIX = "platform-job-";

    public static final String INTERNAL_LOCK_PREFIX = "platform-internal-";

    public static final int LOCK_OVERHEAD_SECONDS = 60;

    public static final int STALE_MULTIPLIER = 2;

    private JobLockWindow() {
    }

    public static String lockName(String jobCode) {
        return JOB_LOCK_PREFIX + jobCode;
    }

    public static String retryScanLockName() {
        return INTERNAL_LOCK_PREFIX + "retry-scan";
    }

    public static Duration lockAtMostFor(int timeoutSeconds, int backoffSeconds) {
        return Duration.ofSeconds(Math.max(1, timeoutSeconds) + Math.max(0, backoffSeconds) + LOCK_OVERHEAD_SECONDS);
    }

    public static Duration lockAtMostFor(Job job) {
        return lockAtMostFor(job.getTimeoutSeconds(), job.getBackoffSeconds());
    }

    public static Instant staleBefore(int timeoutSeconds, int backoffSeconds, Instant now) {
        return now.minus(lockAtMostFor(timeoutSeconds, backoffSeconds).multipliedBy(STALE_MULTIPLIER));
    }

    public static Instant staleBefore(Job job, Instant now) {
        return staleBefore(job.getTimeoutSeconds(), job.getBackoffSeconds(), now);
    }
}
