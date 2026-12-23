package com.eaio.workflow.api.dto;

import java.util.List;

public record DefinitionDiffDTO(
        ProcessDefinitionDTO from,
        ProcessDefinitionDTO to,
        List<String> addedNodes,
        List<String> removedNodes,
        List<String> changedNodes,
        List<String> changedBindings) {
}
