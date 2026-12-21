package com.eaio.workflow.api.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 按定义 ID 操作的最小命令（Get/Copy/Publish/Del/Diff 入参）。
 */
public record DefinitionIdCmd(@NotNull Long id) {
}
