package com.eaio.oa.doc;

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
@TableName(value = "eaio_oa.doc", autoResultMap = true)
public class Doc {

    @TableId(type = IdType.INPUT)
    private Long id;
    private String name;
    private Long folderId;
    private Long ownerId;
    private Long orgId;
    private Long fileId;
    private Long currentVersionId;
    private String visibility;
    private String summary;
    @TableField(typeHandler = JsonbStringTypeHandler.class)
    private String tags;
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
