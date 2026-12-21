package com.eaio.workflow.api.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 版本对比查询（Diff 入参）。
 */
public record DefinitionDiffQuery(
        @NotNull Long fromId,
        @NotNull Long toId) {
}
