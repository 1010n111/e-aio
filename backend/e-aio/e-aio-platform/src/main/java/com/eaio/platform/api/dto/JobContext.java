package com.eaio.platform.api.dto;

import java.time.Instant;
import java.util.Map;

public record JobContext(
        String jobCode,
        Map<String, String> params,
        long runId,
        int attempt,
        String traceId,
        Instant deadline) {

    public JobContext {
        params = params == null ? Map.of() : Map.copyOf(params);
    }

    public boolean expired() {
        return deadline != null && !Instant.now().isBefore(deadline);
    }
}
