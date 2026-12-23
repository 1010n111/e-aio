package com.eaio.mdm.domain.instance;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.eaio.mdm.infrastructure.persistence.JsonbStringTypeHandler;

import lombok.Data;

@Data
@TableName(value = "eaio_mdm.md_change", autoResultMap = true)
public class MdChange {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long typeId;
    private String typeCode;
    private Long instanceId;
    private String changeType;

    @TableField(value = "before_json", typeHandler = JsonbStringTypeHandler.class)
    private String beforeJson;
    @TableField(value = "after_json", typeHandler = JsonbStringTypeHandler.class)
    private String afterJson;

    private String reason;
    private String status;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long approvalInstanceId;
    private Long applicantId;
    private Long orgId;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Instant appliedAt;
    private Integer version;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
}
