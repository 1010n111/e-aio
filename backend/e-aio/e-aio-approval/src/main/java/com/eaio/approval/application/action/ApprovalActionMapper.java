package com.eaio.approval.application.action;

import com.eaio.approval.api.dto.ApprovalActionResultDTO;
import com.eaio.workflow.api.dto.TaskCompleteResult;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface ApprovalActionMapper {

    ApprovalActionResultDTO toActionResult(TaskCompleteResult result);
}
