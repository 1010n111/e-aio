package com.eaio.approval.api.dto;

import java.util.List;

import com.eaio.workflow.api.dto.FormDataDTO;
import com.eaio.workflow.api.dto.FormTemplateDTO;

public record ApprovalDetailDTO(
        ApprovalInstanceDTO instance,
        List<ApprovalTaskDTO> tasks,
        List<ApprovalTimelineItem> timeline,
        FormTemplateDTO formTemplate,
        List<FormDataDTO> formData,
        String ruleCode,
        String defKey) {
}
