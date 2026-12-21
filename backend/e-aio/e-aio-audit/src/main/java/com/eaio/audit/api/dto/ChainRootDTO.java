package com.eaio.audit.api.dto;

import java.time.Instant;

public record ChainRootDTO(
        String chainKey,
        long fromSeq,
        long toSeq,
        String rootHash,
        Instant computedAt,
        boolean verified,
        Long mismatchSeq) {
}
