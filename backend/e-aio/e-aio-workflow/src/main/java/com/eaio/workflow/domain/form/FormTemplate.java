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
@TableName(value = "eaio_workflow.form_template", autoResultMap = true)
public class FormTemplate {

    @TableId(type = IdType.INPUT)
    private Long id;

    private String formKey;
    private String name;
    private Integer formVersion;
    private String status;

    @TableField(value = "schema_json", typeHandler = JsonbStringTypeHandler.class)
    private String schemaJson;

    @TableField(value = "ui_schema_json", typeHandler = JsonbStringTypeHandler.class)
    private String uiSchemaJson;

    private String description;
    private Instant publishedAt;
    private Long publishedBy;
    private Instant createdAt;
    private Long createdBy;
    private Instant updatedAt;
    private Long updatedBy;

    @Version
    private Integer version;

    @TableLogic
    private Boolean deleted;
}
