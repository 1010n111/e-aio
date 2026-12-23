package com.eaio.workflow.domain.definition;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.eaio.workflow.infrastructure.persistence.JsonbStringTypeHandler;

import lombok.Data;

@Data
@TableName(value = "eaio_workflow.process_definition", autoResultMap = true)
public class ProcessDefinition {

    @TableId(type = IdType.INPUT)
    private Long id;

    private String defKey;
    private String name;
    private String category;
    private Integer defVersion;
    private String status;
    private String flowableDefId;
    private String bpmnXml;

    @TableField(value = "variable_schema", typeHandler = JsonbStringTypeHandler.class)
    private String variableSchema;

    private String bizResourceCode;
    private String description;
    private Instant publishedAt;
    private Long publishedBy;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;

    @Version
    private Integer version;

    @TableLogic
    private Boolean deleted;
}
