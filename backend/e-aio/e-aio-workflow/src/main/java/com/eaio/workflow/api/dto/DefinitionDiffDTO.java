package com.eaio.workflow.api.dto;

import java.util.List;

/**
 * 两个流程定义版本的最小差异（P1-6 册 5.2）：节点增删改、节点条件变化与表单绑定变化。
 */
public record DefinitionDiffDTO(
        ProcessDefinitionDTO from,
        ProcessDefinitionDTO to,
        List<String> addedNodes,
        List<String> removedNodes,
        List<String> changedNodes,
        List<String> changedBindings) {
}
