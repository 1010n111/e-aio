package com.eaio.platform.api.dto;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record JobTriggerCmd(
        @NotBlank @Size(max = 64) String jobCode,
        Map<String, String> params) {
}
