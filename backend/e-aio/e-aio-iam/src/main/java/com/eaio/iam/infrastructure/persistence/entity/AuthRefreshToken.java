package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.auth_refresh_token")
public class AuthRefreshToken {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private Long sessionId;
    private String familyId;
    private String tokenHash;
    private String parentHash;
    private String rotatedTo;
    private Instant issuedAt;
    private Instant expiresAt;
    private Instant usedAt;
    private String status;
    private Instant createdAt;
    private Long createdBy;
}
