package com.eaio.workflow.domain.form;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.eaio.workflow.infrastructure.persistence.JsonbStringTypeHandler;

import lombok.Data;

@Data
@TableName(value = "eaio_workflow.form_data", autoResultMap = true)
public class FormData {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long instanceId;
    private String nodeKey;
    private Long formTemplateId;
    private Integer formVersion;

    @TableField(value = "data_json", typeHandler = JsonbStringTypeHandler.class)
    private String dataJson;

    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;

    @Version
    private Integer version;

    @TableLogic
    private Boolean deleted;
}
