package com.eaio.portal.infrastructure.persistence.entity;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("eaio_portal.event_consume_record")
public class EventConsumeRecordEntity {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;

    private String eventId;

    private String consumer;

    private String businessId;

    private Instant consumedAt;
}
