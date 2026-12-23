package com.eaio.mdm.api.dto;

import jakarta.validation.constraints.NotNull;

public record MasterDataInstanceIdCmd(@NotNull Long instanceId) {
}
