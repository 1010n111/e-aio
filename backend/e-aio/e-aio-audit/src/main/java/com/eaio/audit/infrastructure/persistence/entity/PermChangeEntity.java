package com.eaio.audit.infrastructure.persistence.entity;

import lombok.Data;
import java.time.Instant;
import java.util.UUID;

@Data
public class PermChangeEntity {
    private Long id;
    private UUID eventUid;
    private String chainKey;
    private Long chainSeq;
    private Instant occurredAt;
    private Long operatorId;
    private String operatorName;
    private Long orgId;
    private Long targetUserId;
    private Long targetRoleId;
    private Long targetOrgId;
    private String changeType;
    private String objectType;
    private String objectId;
    private String beforeSnapshot;
    private String afterSnapshot;
    private String result;
    private Integer errorCode;
    private String summary;
    private String traceId;
    private String idempotencyKey;
    private String source;
    private String prevHash;
    private String rowHash;
    private String hashAlgo;
    private Instant createdAt;
    private Long createdBy;
}
