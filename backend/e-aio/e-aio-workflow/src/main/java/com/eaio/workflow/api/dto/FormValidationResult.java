package com.eaio.workflow.api.dto;

import java.util.List;

public record FormValidationResult(boolean valid, List<FormFieldError> errors) {
}
