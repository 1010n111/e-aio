package com.eaio.mdm.domain.instance;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.eaio.mdm.infrastructure.persistence.JsonbStringTypeHandler;

import lombok.Data;

@Data
@TableName(value = "eaio_mdm.md_instance", autoResultMap = true)
public class MdInstance {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long typeId;
    private String typeCode;
    private String code;
    private String name;
    private String nameNorm;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long categoryId;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long orgId;
    private String visibility;
    private String status;

    @TableField(value = "attrs", typeHandler = JsonbStringTypeHandler.class)
    private String attrs;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Instant effectiveAt;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Instant archivedAt;

    @Version
    private Integer version;

    @TableLogic
    private Boolean deleted;

    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
}
