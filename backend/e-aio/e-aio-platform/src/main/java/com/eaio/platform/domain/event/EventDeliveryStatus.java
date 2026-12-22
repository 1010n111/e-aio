package com.eaio.platform.domain.event;

import java.util.Locale;

public enum EventDeliveryStatus {

    RETRYING,

    DONE,

    DEAD;

    public boolean isTerminal() {
        return this == DONE || this == DEAD;
    }

    public static boolean isValid(String name) {
        if (name == null) {
            return false;
        }
        String normalized = name.trim().toUpperCase(Locale.ROOT);
        for (EventDeliveryStatus status : values()) {
            if (status.name().equals(normalized)) {
                return true;
            }
        }
        return false;
    }
}
