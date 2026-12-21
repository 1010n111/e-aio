package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.auth_session")
public class AuthSession {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private String sid;
    private Long userId;
    private Long orgId;
    private String refreshFamilyId;
    private String loginType;
    private String device;
    private String userAgent;
    private String loginIp;
    private String status;
    private String revokedReason;
    private Instant lastSeenAt;
    private Instant expiresAt;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}
