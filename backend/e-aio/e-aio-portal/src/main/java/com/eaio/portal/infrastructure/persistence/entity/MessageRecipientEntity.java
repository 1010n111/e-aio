package com.eaio.portal.infrastructure.persistence.entity;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("eaio_portal.message_recipient")
public class MessageRecipientEntity {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;

    private Long messageId;

    private Long userId;

    private Boolean read;

    private Instant readAt;

    private Boolean mentioned;

    private Boolean deleted;

    private Instant createdAt;
}
