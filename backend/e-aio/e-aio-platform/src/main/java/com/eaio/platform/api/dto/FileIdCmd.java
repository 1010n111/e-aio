package com.eaio.platform.api.dto;

import jakarta.validation.constraints.NotNull;

public record FileIdCmd(@NotNull Long fileId) {
}
