package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.field_permission")
public class FieldPermission {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private Long roleId;
    private String resourceCode;
    private String fieldName;
    private Boolean visible;
    private Boolean editable;
    private String maskType;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    private Boolean deleted;
}
