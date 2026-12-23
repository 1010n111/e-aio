package com.eaio.mdm.api.dto;

import jakarta.validation.constraints.NotNull;

public record MasterDataSubmitCmd(@NotNull Long instanceId, String comment) {
}
