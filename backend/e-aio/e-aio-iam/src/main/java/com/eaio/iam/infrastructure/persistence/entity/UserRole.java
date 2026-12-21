package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.user_role")
public class UserRole {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private Long userId;
    private Long roleId;
    private Long orgScopeId;
    private String status;
    private Instant startAt;
    private Instant endAt;
    private Long grantedBy;
    private Instant grantedAt;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}
