package com.eaio.mdm.api.dto;

import jakarta.validation.constraints.NotBlank;

public record MdChangeFeedQuery(@NotBlank String targetCode, Long cursorId, Integer limit) {
}
