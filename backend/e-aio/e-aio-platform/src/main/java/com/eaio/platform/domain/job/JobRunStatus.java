package com.eaio.platform.domain.job;

import java.util.Locale;

public enum JobRunStatus {

    RUNNING,

    SUCCESS,

    FAILED,

    TIMEOUT,

    RETRYING,

    SKIPPED;

    public boolean isTerminal() {
        return this == SUCCESS || this == FAILED || this == TIMEOUT;
    }

    public static boolean isValid(String name) {
        if (name == null) {
            return false;
        }
        String normalized = name.trim().toUpperCase(Locale.ROOT);
        for (JobRunStatus status : values()) {
            if (status.name().equals(normalized)) {
                return true;
            }
        }
        return false;
    }
}
