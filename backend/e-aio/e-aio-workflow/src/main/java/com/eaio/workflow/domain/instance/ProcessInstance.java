package com.eaio.workflow.domain.instance;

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
@TableName(value = "eaio_workflow.process_instance", autoResultMap = true)
public class ProcessInstance {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long definitionId;
    private String defKey;
    private Integer defVersion;
    private String flowableInstanceId;
    private String bizType;
    private String bizId;
    private String title;

    @TableField(value = "summary", typeHandler = JsonbStringTypeHandler.class)
    private String summary;

    private String bizUrl;
    private String source;
    private Long initiatorId;
    private Long orgId;
    private String status;
    private String result;
    private String currentNodeKey;
    private String currentNodeName;
    private Instant startedAt;
    private Instant endedAt;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;

    @Version
    private Integer version;

    @TableLogic
    private Boolean deleted;
}
