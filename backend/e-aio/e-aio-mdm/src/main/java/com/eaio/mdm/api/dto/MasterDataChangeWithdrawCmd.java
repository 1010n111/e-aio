package com.eaio.mdm.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record MasterDataChangeWithdrawCmd(@NotNull Long id, @Size(max = 500) String reason) {
}
