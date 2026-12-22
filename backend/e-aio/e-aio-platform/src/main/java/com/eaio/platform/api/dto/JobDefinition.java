package com.eaio.platform.api.dto;

public record JobDefinition(
        String jobCode,
        String jobName,
        String cron,
        String handlerCode,
        String description,
        Integer timeoutSeconds,
        Integer retryMax,
        Integer backoffSeconds,
        Boolean allowConcurrent,
        Boolean defaultEnabled) {
}
