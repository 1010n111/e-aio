package com.eaio.mdm.api.dto;

import jakarta.validation.constraints.NotNull;

public record MasterDataIdCmd(@NotNull Long id) {
}
