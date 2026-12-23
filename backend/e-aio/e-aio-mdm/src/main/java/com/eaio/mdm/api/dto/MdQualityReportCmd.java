package com.eaio.mdm.api.dto;

import jakarta.validation.constraints.NotBlank;

public record MdQualityReportCmd(@NotBlank String typeCode) {
}
