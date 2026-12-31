package com.eaio.audit.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.eaio.audit.infrastructure.persistence.JsonbStringTypeHandler;
import lombok.Data;
import java.time.Instant;

@Data
@TableName(value = "eaio_audit.audit_query_preset", autoResultMap = true)
public class QueryPresetEntity {
    @TableId(type = IdType.INPUT)
    private Long id;
    private String presetCode;
    private String presetName;
    private String presetType;
    @TableField(typeHandler = JsonbStringTypeHandler.class)
    private String presetJson;
    private Long ownerUserId;
    private Long orgId;
    private Boolean shared;
    private Integer sortOrder;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    private Integer version;
    @TableLogic
    private Boolean deleted;
}
