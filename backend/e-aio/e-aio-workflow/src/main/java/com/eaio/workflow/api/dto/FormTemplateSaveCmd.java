package com.eaio.workflow.api.dto;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record FormTemplateSaveCmd(
        Long id,
        @NotBlank @Size(max = 64) String formKey,
        @NotBlank @Size(max = 128) String name,
        @NotEmpty Map<String, Object> schemaJson,
        Map<String, Object> uiSchemaJson,
        @Size(max = 512) String description) {
}
