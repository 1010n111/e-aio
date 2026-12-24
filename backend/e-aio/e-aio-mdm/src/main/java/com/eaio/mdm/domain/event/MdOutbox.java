package com.eaio.mdm.domain.event;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.eaio.mdm.infrastructure.persistence.JsonbStringTypeHandler;

import lombok.Data;

@Data
@TableName(value = "eaio_mdm.md_outbox", autoResultMap = true)
public class MdOutbox {

    @TableId(type = IdType.INPUT)
    private Long id;

    private String eventId;
    private String eventType;
    private String aggregateType;
    private Long aggregateId;

    @TableField(value = "payload_json", typeHandler = JsonbStringTypeHandler.class)
    private String payloadJson;

    private String status;
    private Integer attempts;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Instant nextRetryAt;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String lastError;
    private Instant occurredAt;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Instant deliveredAt;
    private Instant createdAt;
}
