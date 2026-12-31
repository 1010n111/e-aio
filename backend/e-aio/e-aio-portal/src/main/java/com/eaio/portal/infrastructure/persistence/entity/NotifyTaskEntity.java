package com.eaio.portal.infrastructure.persistence.entity;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.eaio.portal.infrastructure.persistence.JsonbStringTypeHandler;
import lombok.Data;

@Data
@TableName(value = "eaio_portal.notify_task", autoResultMap = true)
public class NotifyTaskEntity {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;

    private String channel;

    private String templateCode;

    private String title;

    private String content;

    private Long receiverUserId;

    private String receiverAddress;

    @TableField(value = "params_json", typeHandler = JsonbStringTypeHandler.class)
    private String paramsJson;

    private String bizType;

    private Long bizId;

    private String status;

    private Integer attempts;

    private Integer maxAttempts;

    private Instant nextRetryAt;

    private Instant sentAt;

    private String lastError;

    private String idempotencyKey;

    private String sourceEventId;

    private Instant createdAt;

    private Instant updatedAt;
}
