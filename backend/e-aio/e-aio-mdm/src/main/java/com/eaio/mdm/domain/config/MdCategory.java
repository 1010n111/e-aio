package com.eaio.mdm.domain.config;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;

import lombok.Data;

@Data
@TableName(value = "eaio_mdm.md_category", autoResultMap = true)
public class MdCategory {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long typeId;
    private String typeCode;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long parentId;
    private String code;
    private String name;
    private String path;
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
