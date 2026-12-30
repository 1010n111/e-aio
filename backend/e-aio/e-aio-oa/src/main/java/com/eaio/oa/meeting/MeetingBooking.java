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
@TableName(value = "eaio_oa.meeting_booking", autoResultMap = true)
public class MeetingBooking {

    @TableId(type = IdType.INPUT)
    private Long id;
    private Long roomId;
    private String title;
    private Long organizerId;
    private Instant startTime;
    private Instant endTime;
    @TableField(typeHandler = JsonbStringTypeHandler.class)
    private String attendeeIds;
    private String remark;
    private String status;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    @Version
    private Integer version;
    @TableLogic
    private Boolean deleted;
}
