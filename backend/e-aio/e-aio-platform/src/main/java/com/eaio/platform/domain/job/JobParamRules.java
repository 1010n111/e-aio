package com.eaio.platform.domain.job;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public final class JobParamRules {

    private static final List<String> SECRET_MARKERS = List.of("password", "secret", "token", "key");

    private JobParamRules() {
    }

    public static Optional<String> firstSecretKey(Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return Optional.empty();
        }
        for (String key : params.keySet()) {
            if (key == null) {
                continue;
            }
            String normalized = key.toLowerCase(Locale.ROOT);
            for (String marker : SECRET_MARKERS) {
                if (normalized.contains(marker)) {
                    return Optional.of(key);
                }
            }
        }
        return Optional.empty();
    }
}
