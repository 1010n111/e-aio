package com.eaio.audit.api.dto;

public record ChainVerifyResultDTO(
        String chainKey,
        long fromSeq,
        long toSeq,
        boolean verified,
        long checkedRows,
        Long mismatchSeq,
        String mismatchType,
        String expectedHash,
        String actualHash,
        long elapsedMs) {
}
