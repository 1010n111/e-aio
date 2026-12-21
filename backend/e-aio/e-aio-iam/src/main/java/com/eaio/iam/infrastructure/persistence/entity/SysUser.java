package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.sys_user")
public class SysUser {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private String username;
    private String nickname;
    private String realName;
    private String mobile;
    private String email;
    private String userType;
    private String status;
    private String passwordHash;
    private Instant passwordUpdatedAt;
    private Boolean mustChangePassword;
    private Boolean mfaEnabled;
    private String mfaSecret;
    private String mfaSecretKid;
    private Instant mfaEnrolledAt;
    private String source;
    private String externalId;
    private Boolean superAdmin;
    private Integer tokenVersion;
    private Integer failCount;
    private Instant lockedUntil;
    private Instant lastLoginAt;
    private String lastLoginIp;
    private String remark;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}
