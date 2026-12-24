package com.eaio.mdm.domain.event;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.eaio.mdm.infrastructure.persistence.JsonbStringTypeHandler;

import lombok.Data;

@Data
@TableName(value = "eaio_mdm.md_change_feed", autoResultMap = true)
public class MdChangeFeed {

    @TableId(type = IdType.INPUT)
    private Long id;

    private String eventId;
    private String typeCode;
    private Long instanceId;
    private String code;
    private String operation;
    private Long orgId;

    @TableField(value = "payload_json", typeHandler = JsonbStringTypeHandler.class)
    private String payloadJson;

    private Instant occurredAt;
    private Instant createdAt;
}
