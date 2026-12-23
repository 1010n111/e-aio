package com.eaio.workflow.domain.definition;

import java.time.Instant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("eaio_workflow.process_form_binding")
public class ProcessFormBinding {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long definitionId;
    private String nodeKey;
    private Long formTemplateId;
    private Instant createdAt;
}
