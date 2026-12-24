package com.eaio.mdm.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record MdCodeRuleSaveCmd(Long id, @NotBlank String typeCode, @NotBlank String pattern, String prefix,
                                String dateFormat, @Min(1) @Max(12) int seqLength, long seqStart,
                                @Min(1) int seqStep, boolean allowManual) {
}
