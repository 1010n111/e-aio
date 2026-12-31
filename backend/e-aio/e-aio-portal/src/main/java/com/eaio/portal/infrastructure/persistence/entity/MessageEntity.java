package com.eaio.portal.infrastructure.persistence.entity;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("eaio_portal.message")
public class MessageEntity {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;

    private String category;

    private String title;

    private Instant publishedAt;
}
