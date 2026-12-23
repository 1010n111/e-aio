package com.eaio.mdm.domain.config;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.eaio.mdm.infrastructure.persistence.JsonbStringTypeHandler;

import lombok.Data;

@Data
@TableName(value = "eaio_mdm.md_attribute", autoResultMap = true)
public class MdAttribute {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long typeId;
    private String typeCode;
    private String attrCode;
    private String name;
    private String dataType;
    private Boolean required;
    private Boolean uniqueFlag;
    private Boolean editable;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String defaultValue;

    @TableField(value = "validation", typeHandler = JsonbStringTypeHandler.class)
    private String validation;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String unit;
    private Boolean sensitive;
    private Boolean indexed;
    private Integer sortOrder;
    private String status;

    @Version
    private Integer version;

    @TableLogic
    private Boolean deleted;

    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;
}
