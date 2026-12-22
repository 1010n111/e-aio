package com.eaio.platform.api.dto;

import jakarta.validation.constraints.NotBlank;

public record ExcelExportCmd(
        @NotBlank String bizType,
        String templateCode,
        String requestJson) {
}
