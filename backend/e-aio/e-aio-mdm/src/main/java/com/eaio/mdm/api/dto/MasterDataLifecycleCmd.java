package com.eaio.mdm.api.dto;

import jakarta.validation.constraints.NotNull;

public record MasterDataLifecycleCmd(@NotNull Long instanceId, String reason) {
}
