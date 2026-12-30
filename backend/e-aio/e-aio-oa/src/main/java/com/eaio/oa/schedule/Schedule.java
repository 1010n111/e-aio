package com.eaio.oa.schedule;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

@Data
@TableName("eaio_oa.schedule")
public class Schedule {

    @TableId(type = IdType.INPUT)
    private Long id;
    private Long ownerId;
    private Long orgId;
    private String title;
    private String description;
    private Instant startTime;
    private Instant endTime;
    private Boolean allDay;
    private String location;
    private String visibility;
    private String sourceType;
    private Long sourceId;
    private Integer reminderMinutes;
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
