package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.event_outbox")
public class EventOutbox {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private String eventId;
    private String eventType;
    private String aggregateType;
    private String aggregateId;
    private String payloadJson;
    private Long orgId;
    private Long operatorId;
    private String status;
    private Integer retryCount;
    private Instant nextRetryAt;
    private String lastError;
    private Boolean awaitingConsumer;
    private Instant occurredAt;
    private Instant publishedAt;
    private Instant createdAt;
}
