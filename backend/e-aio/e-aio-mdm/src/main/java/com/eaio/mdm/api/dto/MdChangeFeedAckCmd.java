package com.eaio.mdm.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record MdChangeFeedAckCmd(@NotBlank String targetCode, @NotNull Long cursorId) {
}
