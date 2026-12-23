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
@TableName(value = "eaio_mdm.md_type", autoResultMap = true)
public class MdType {

    @TableId(type = IdType.INPUT)
    private Long id;

    private String code;
    private String name;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;
    private String maintainScope;
    private Boolean approvalRequired;
    private Boolean dedupEnabled;

    @TableField(value = "dedup_keys", typeHandler = JsonbStringTypeHandler.class)
    private String dedupKeys;

    private Boolean codeRuleEnabled;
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
