package com.eaio.portal.infrastructure.persistence.entity;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("eaio_portal.quick_entry")
public class QuickEntryEntity {

    @TableId(value = "id", type = IdType.INPUT)
    private Long id;

    private Long userId;

    private String name;

    private String icon;

    private String route;

    private String permission;

    private Integer sortOrder;

    private Instant createdAt;

    private Long createdBy;

    private Instant updatedAt;

    private Long updatedBy;

    private Integer version;

    @TableLogic
    private Boolean deleted;
}
