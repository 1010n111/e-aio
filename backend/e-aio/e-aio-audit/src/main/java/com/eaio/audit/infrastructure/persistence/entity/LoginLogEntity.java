package com.eaio.audit.infrastructure.persistence.entity;

import lombok.Data;
import java.time.Instant;
import java.util.UUID;

@Data
public class LoginLogEntity {
    private Long id;
    private UUID eventUid;
    private String chainKey;
    private Long chainSeq;
    private Instant occurredAt;
    private String username;
    private Long userId;
    private String loginType;
    private String result;
    private String failReason;
    private String ip;
    private String device;
    private String sessionId;
    private String traceId;
    private String userAgent;
    private String prevHash;
    private String rowHash;
    private String hashAlgo;
    private Instant createdAt;
    private Long createdBy;
}
