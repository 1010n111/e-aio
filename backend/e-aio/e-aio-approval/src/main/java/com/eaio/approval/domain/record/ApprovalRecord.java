package com.eaio.approval.domain.record;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.eaio.approval.infrastructure.persistence.JsonbStringTypeHandler;

import lombok.Data;

@Data
@TableName(value = "eaio_approval.approval_record", autoResultMap = true)
public class ApprovalRecord {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long instanceId;
    private Long taskId;
    private String nodeKey;
    private String nodeName;
    private String action;
    private Long operatorId;
    private Long operatorOrgId;
    private String comment;

    @TableField(value = "attachment_ids", typeHandler = JsonbStringTypeHandler.class)
    private String attachmentIds;

    @TableField(value = "form_snapshot", typeHandler = JsonbStringTypeHandler.class)
    private String formSnapshot;

    @TableField(value = "detail", typeHandler = JsonbStringTypeHandler.class)
    private String detail;

    private Instant createdAt;
}
