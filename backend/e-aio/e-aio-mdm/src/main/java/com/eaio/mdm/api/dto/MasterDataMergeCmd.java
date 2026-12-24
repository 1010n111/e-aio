package com.eaio.mdm.api.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public record MasterDataMergeCmd(@NotNull Long survivorId, @NotEmpty List<Long> mergedIds, boolean copyAttributes,
                                 @NotBlank String reason) {
}
