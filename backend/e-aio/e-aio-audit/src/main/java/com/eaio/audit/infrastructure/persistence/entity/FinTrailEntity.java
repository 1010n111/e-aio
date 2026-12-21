package com.eaio.audit.infrastructure.persistence.entity;

import lombok.Data;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
public class FinTrailEntity {
    private Long id;
    private UUID eventUid;
    private String chainKey;
    private Long chainSeq;
    private Instant occurredAt;
    private String bizType;
    private String bizId;
    private String period;
    private String action;
    private BigDecimal amount;
    private String currency;
    private Long orgId;
    private Long operatorId;
    private String operatorName;
    private String summary;
    private String detail;
    private String result;
    private Integer errorCode;
    private String traceId;
    private String source;
    private String prevHash;
    private String rowHash;
    private String hashAlgo;
    private Instant createdAt;
    private Long createdBy;
}
