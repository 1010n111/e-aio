package com.eaio.workflow.domain.definition;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.eaio.workflow.infrastructure.persistence.JsonbStringTypeHandler;

import lombok.Data;

@Data
@TableName(value = "eaio_workflow.process_condition", autoResultMap = true)
public class ProcessCondition {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long definitionId;
    private String sourceNodeKey;
    private String targetNodeKey;

    @TableField(value = "condition_json", typeHandler = JsonbStringTypeHandler.class)
    private String conditionJson;

    private String exprText;
    private Integer sortOrder;
    private Boolean isDefault;
    private Instant createdAt;
}
