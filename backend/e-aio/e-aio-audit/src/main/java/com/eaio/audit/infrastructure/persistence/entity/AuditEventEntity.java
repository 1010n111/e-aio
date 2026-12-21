package com.eaio.audit.infrastructure.persistence.entity;

import lombok.Data;
import java.time.Instant;
import java.util.UUID;

@Data
public class AuditEventEntity {
    private Long id;
    private UUID eventUid;
    private String chainKey;
    private Long chainSeq;
    private Instant occurredAt;
    private Long operatorId;
    private String operatorName;
    private Long orgId;
    private String module;
    private String action;
    private String objectType;
    private String objectId;
    private String summary;
    private String beforeValue;
    private String afterValue;
    private String result;
    private Integer errorCode;
    private String ip;
    private String userAgent;
    private String traceId;
    private String requestPath;
    private Integer durationMs;
    private String idempotencyKey;
    private String source;
    private String prevHash;
    private String rowHash;
    private String hashAlgo;
    private Instant createdAt;
    private Long createdBy;
}
