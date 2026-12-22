package com.eaio.platform.api.dto;

import java.time.Instant;
import java.util.Map;

public record JobDTO(
        long id,
        String jobCode,
        String jobName,
        String handlerCode,
        String cron,
        Map<String, String> params,
        boolean enabled,
        int timeoutSeconds,
        int retryMax,
        int backoffSeconds,
        boolean allowConcurrent,
        Instant nextRunTime,
        Instant lastRunTime,
        String lastStatus,
        String remark,
        boolean scheduled,
        boolean running,
        int version) {
}
