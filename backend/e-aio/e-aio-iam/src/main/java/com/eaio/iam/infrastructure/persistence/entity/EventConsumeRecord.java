package com.eaio.iam.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.Instant;

@Data
@TableName("eaio_iam.event_consume_record")
public class EventConsumeRecord {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;
    private String eventId;
    private String consumer;
    private String businessId;
    private Instant createdAt;
}
