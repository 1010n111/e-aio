package com.eaio.audit.infrastructure.persistence.entity;

import lombok.Data;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
public class AlertEntity {
    private Long id;
    private String ruleCode;
    private Integer level;
    private String fingerprint;
    private String subjectKey;
    private String chainKey;
    private UUID eventUid;
    private Instant windowStart;
    private BigDecimal hitValue;
    private String detail;
    private String notifyChannel;
    private String notifyStatus;
    private Integer notifyAttempts;
    private String notifyError;
    private String ackStatus;
    private Long ackBy;
    private Instant ackAt;
    private Instant createdAt;
    private Long createdBy;
}
