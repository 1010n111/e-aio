package com.eaio.workflow.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 按流程定义键查询版本清单的命令（GetVersions 入参）。
 */
public record DefinitionKeyCmd(@NotBlank @Size(max = 64) String defKey) {
}
