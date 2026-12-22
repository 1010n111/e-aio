package com.eaio.platform.api.dto;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record JobSaveCmd(
        @NotBlank @Size(max = 64) String jobCode,
        @NotBlank @Size(max = 128) String jobName,
        @NotBlank @Size(max = 128) String handlerCode,
        @NotBlank @Size(max = 64) String cron,
        Map<String, String> params,
        Boolean enabled,
        Integer timeoutSeconds,
        Integer retryMax,
        Integer backoffSeconds,
        Boolean allowConcurrent,
        @Size(max = 255) String remark,
        Integer version) {
}
