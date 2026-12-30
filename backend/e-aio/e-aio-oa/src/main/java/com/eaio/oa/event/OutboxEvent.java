package com.eaio.oa.event;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.eaio.oa.infrastructure.persistence.JsonbStringTypeHandler;

import lombok.Data;

@Data
@TableName(value = "eaio_oa.event_outbox", autoResultMap = true)
public class OutboxEvent {

    @TableId(type = IdType.INPUT)
    private Long id;
    private String eventId;
    private String eventType;
    private String aggregateType;
    private Long aggregateId;
    @TableField(typeHandler = JsonbStringTypeHandler.class)
    private String payloadJson;
    private String status;
    private Integer attempts;
    private Instant nextRetryAt;
    private String lastError;
    private Instant occurredAt;
    private Instant deliveredAt;
    private Instant createdAt;
}
