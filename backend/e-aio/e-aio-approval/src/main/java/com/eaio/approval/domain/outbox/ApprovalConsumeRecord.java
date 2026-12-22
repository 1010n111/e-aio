package com.eaio.approval.domain.outbox;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("eaio_approval.event_consume_record")
public class ApprovalConsumeRecord {

    @TableId(type = IdType.INPUT)
    private Long id;

    private String eventId;
    private String consumer;
    private String businessId;
    private Instant createdAt;
}
