package com.eaio.platform.domain.dict;

import java.util.Locale;

public enum DictStatus {

    ENABLED,

    DISABLED;

    public static boolean isValid(String name) {
        if (name == null) {
            return false;
        }
        String normalized = name.trim().toUpperCase(Locale.ROOT);
        for (DictStatus status : values()) {
            if (status.name().equals(normalized)) {
                return true;
            }
        }
        return false;
    }

    public static DictStatus fromName(String name) {
        if (name == null || name.isBlank()) {
            return ENABLED;
        }
        return valueOf(name.trim().toUpperCase(Locale.ROOT));
    }
}
