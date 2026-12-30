package com.eaio.oa.meeting;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.eaio.oa.infrastructure.persistence.JsonbStringTypeHandler;
import lombok.Data;

@Data
@TableName(value = "eaio_oa.meeting_minutes", autoResultMap = true)
public class MeetingMinutes {

    @TableId(type = IdType.INPUT)
    private Long id;
    private Long bookingId;
    private String content;
    @TableField(typeHandler = JsonbStringTypeHandler.class)
    private String actionItems;
    private Long authorId;
    private String status;
    private Instant publishedAt;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    @Version
    private Integer version;
    @TableLogic
    private Boolean deleted;
}
