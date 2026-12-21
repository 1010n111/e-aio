package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.sod_rule")
public class SodRule {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private String code;
    private String name;
    private String severity;
    private String scopeType;
    private Long orgId;
    private Boolean enforce;
    private String status;
    private String description;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}
