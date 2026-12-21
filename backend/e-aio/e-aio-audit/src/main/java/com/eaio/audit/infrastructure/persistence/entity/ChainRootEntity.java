package com.eaio.audit.infrastructure.persistence.entity;

import lombok.Data;
import java.time.Instant;

@Data
public class ChainRootEntity {
    private Long id;
    private String chainKey;
    private Long fromSeq;
    private Long toSeq;
    private String rootHash;
    private Instant computedAt;
    private Long rowCount;
    private Boolean verified;
    private Long mismatchSeq;
    private String mismatchType;
    private Integer elapsedMs;
    private String jobRunId;
    private Instant createdAt;
    private Long createdBy;
}
