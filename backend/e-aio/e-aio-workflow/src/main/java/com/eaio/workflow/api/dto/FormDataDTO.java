package com.eaio.workflow.api.dto;

import java.util.Map;

public record FormDataDTO(
        Long id,
        Long instanceId,
        String nodeKey,
        Long formTemplateId,
        Integer formVersion,
        Map<String, Object> dataJson) {
}
