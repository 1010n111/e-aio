package com.eaio.platform.domain.job;

import java.util.Locale;

public enum JobTriggerType {

    CRON,

    MANUAL,

    RETRY;

    public static boolean isValid(String name) {
        if (name == null) {
            return false;
        }
        String normalized = name.trim().toUpperCase(Locale.ROOT);
        for (JobTriggerType type : values()) {
            if (type.name().equals(normalized)) {
                return true;
            }
        }
        return false;
    }
}
