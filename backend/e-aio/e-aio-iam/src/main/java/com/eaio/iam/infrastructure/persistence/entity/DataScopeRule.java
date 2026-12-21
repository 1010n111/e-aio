package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.data_scope_rule")
public class DataScopeRule {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private String subjectType;
    private Long subjectId;
    private String resourceCode;
    private String scopeType;
    private String customOrgIds;
    private String effect;
    private Integer priority;
    private Instant validFrom;
    private Instant validTo;
    private String description;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}
