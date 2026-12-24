package com.eaio.mdm.api.dto;

public record MdCodeRuleDTO(Long id, String typeCode, String pattern, String prefix, String dateFormat,
                            int seqLength, long seqStart, int seqStep, boolean allowManual, String status) {
}
