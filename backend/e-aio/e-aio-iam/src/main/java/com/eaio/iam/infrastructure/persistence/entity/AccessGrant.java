package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.access_grant")
public class AccessGrant {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private Long granteeUserId;
    private String grantType;
    private String resourceCode;
    private String businessId;
    private String orgIds;
    private Instant validFrom;
    private Instant validTo;
    private Long grantedBy;
    private String reason;
    private String status;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}
