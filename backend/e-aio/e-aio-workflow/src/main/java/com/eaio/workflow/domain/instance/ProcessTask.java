package com.eaio.workflow.domain.instance;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;

import lombok.Data;

@Data
@TableName("eaio_workflow.process_task")
public class ProcessTask {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long instanceId;
    private String flowableTaskId;
    private String nodeKey;
    private String nodeName;
    private Long assigneeId;
    private Long assigneeOrgId;
    private String status;
    private String action;
    private Instant dueAt;
    private Integer remindCount;
    private Instant lastRemindedAt;
    private Integer escalationLevel;
    private Instant completedAt;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;

    @Version
    private Integer version;

    @TableLogic
    private Boolean deleted;
}
