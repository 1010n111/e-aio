package com.eaio.mdm.domain.config;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;

import lombok.Data;

@Data
@TableName(value = "eaio_mdm.md_code_rule", autoResultMap = true)
public class MdCodeRule {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long typeId;
    private String typeCode;
    private String pattern;
    private String prefix;
    private String dateFormat;
    private Integer seqLength;
    private Long seqStart;
    private Integer seqStep;
    private Boolean allowManual;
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
