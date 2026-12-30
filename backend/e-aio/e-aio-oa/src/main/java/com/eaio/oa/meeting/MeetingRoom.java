package com.eaio.oa.meeting;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

@Data
@TableName("eaio_oa.meeting_room")
public class MeetingRoom {

    @TableId(type = IdType.INPUT)
    private Long id;
    private String code;
    private String name;
    private Long orgId;
    private Integer capacity;
    private String location;
    private String equipment;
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
