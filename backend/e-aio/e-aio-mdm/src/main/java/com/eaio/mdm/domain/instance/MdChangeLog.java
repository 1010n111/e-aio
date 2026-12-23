package com.eaio.mdm.domain.instance;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.eaio.mdm.infrastructure.persistence.JsonbStringTypeHandler;

import lombok.Data;

@Data
@TableName(value = "eaio_mdm.md_change_log", autoResultMap = true)
public class MdChangeLog {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long typeId;
    private String typeCode;
    private Long instanceId;
    private String changeType;

    @TableField(value = "before_json", typeHandler = JsonbStringTypeHandler.class)
    private String beforeJson;
    @TableField(value = "after_json", typeHandler = JsonbStringTypeHandler.class)
    private String afterJson;

    private Long operatorId;
    private Long orgId;
    private String reason;
    private String traceId;
    private Instant createdAt;
}
