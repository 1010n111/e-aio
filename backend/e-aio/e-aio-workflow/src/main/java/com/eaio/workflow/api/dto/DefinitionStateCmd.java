package com.eaio.workflow.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 流程定义状态动作命令（P1-6 册 5.2）：{@code action} ∈ SUSPEND/RESUME/ARCHIVE。
 */
public record DefinitionStateCmd(
        @NotNull Long id,
        @NotBlank String action) {
}
