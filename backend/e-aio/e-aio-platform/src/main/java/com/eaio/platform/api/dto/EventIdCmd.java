package com.eaio.platform.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EventIdCmd(@NotBlank @Size(max = 64) String eventId) {
}
