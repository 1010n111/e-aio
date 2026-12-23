package com.eaio.approval.domain.rule;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.eaio.approval.infrastructure.persistence.JsonbStringTypeHandler;

import lombok.Data;

@Data
@TableName(value = "eaio_approval.approval_rule", autoResultMap = true)
public class ApprovalRule {

    @TableId(type = IdType.INPUT)
    private Long id;

    private String ruleCode;
    private String name;
    private String bizType;
    private Long orgId;
    private Integer priority;

    @TableField(value = "condition_json", typeHandler = JsonbStringTypeHandler.class)
    private String conditionJson;

    private String targetDefKey;
    private Boolean enabled;
    private String description;
    private Instant effectiveFrom;
    private Instant effectiveTo;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;

    @Version
    private Integer version;

    @TableLogic
    private Boolean deleted;
}
