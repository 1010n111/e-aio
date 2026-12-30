package com.eaio.oa.todo;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;

import lombok.Data;

@Data
@TableName("eaio_oa.todo")
public class Todo {

    @TableId(type = IdType.INPUT)
    private Long id;
    private Long userId;
    private String sourceType;
    private String sourceId;
    private String title;
    private String content;
    private String link;
    private String bizType;
    private Long bizId;
    private String priority;
    private Instant dueAt;
    private String status;
    private Instant completedAt;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
    @Version
    private Integer version;
    @TableLogic
    private Boolean deleted;
}
