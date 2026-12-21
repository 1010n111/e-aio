package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.sod_rule_permission")
public class SodRulePermission {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private Long ruleId;
    private String permissionCode;
    private Integer mutualGroup;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}
