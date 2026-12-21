package com.eaio.workflow.api.dto;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 流程定义草稿保存命令（P1-6 册 5.2）：{@code id} 为空新建版本，非空修改草稿。
 */
public record DefinitionSaveCmd(
        Long id,
        @NotBlank @Size(max = 64) String defKey,
        @NotBlank @Size(max = 128) String name,
        String category,
        @NotBlank String bpmnXml,
        Map<String, Object> variableSchema,
        @Size(max = 64) String bizResourceCode,
        @Size(max = 512) String description) {
}
