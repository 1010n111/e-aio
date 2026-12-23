package com.eaio.workflow.domain.instance;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.eaio.workflow.infrastructure.persistence.JsonbStringTypeHandler;

import lombok.Data;

@Data
@TableName(value = "eaio_workflow.process_action", autoResultMap = true)
public class ProcessAction {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long instanceId;
    private Long taskId;
    private String action;
    private String nodeKey;
    private Long operatorId;
    private Long operatorOrgId;
    private String comment;

    @TableField(value = "detail", typeHandler = JsonbStringTypeHandler.class)
    private String detail;

    private Instant createdAt;
}
