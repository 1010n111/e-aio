package com.eaio.workflow.domain.definition;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.eaio.workflow.infrastructure.persistence.JsonbStringTypeHandler;

import lombok.Data;

@Data
@TableName(value = "eaio_workflow.process_node", autoResultMap = true)
public class ProcessNode {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long definitionId;
    private String nodeKey;
    private String nodeName;
    private String nodeType;
    private String parentNodeKey;
    private String assigneeType;

    @TableField(value = "assignee_config", typeHandler = JsonbStringTypeHandler.class)
    private String assigneeConfig;

    private String multiInstanceMode;
    private Long formTemplateId;
    private Integer timeoutSeconds;
    private String timeoutAction;
    private Integer remindIntervalSeconds;
    private String sodPermissionCode;
    private Integer sortOrder;
    private Instant createdAt;
}
