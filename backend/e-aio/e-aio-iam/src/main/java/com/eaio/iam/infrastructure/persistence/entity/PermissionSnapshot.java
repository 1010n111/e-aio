package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.permission_snapshot")
public class PermissionSnapshot {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private Long userId;
    private Long orgId;
    private Integer permissionsVersion;
    private String permissionCodes;
    private String dataScopeSummary;
    private String fieldPermissionSummary;
    private Instant computedAt;
    private Instant expiresAt;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
}
