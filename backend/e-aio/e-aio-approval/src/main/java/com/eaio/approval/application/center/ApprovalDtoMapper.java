package com.eaio.approval.application.center;

import com.eaio.approval.api.dto.ApprovalInstanceDTO;
import com.eaio.approval.api.dto.ApprovalTaskDTO;
import com.eaio.approval.api.dto.ApprovalTimelineItem;
import com.eaio.workflow.api.dto.ProcessInstanceDTO;
import com.eaio.workflow.api.dto.TaskDTO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface ApprovalDtoMapper {

    @Mapping(target = "taskId", source = "id")
    ApprovalTaskDTO toTaskDto(TaskDTO task);

    @Mapping(target = "instanceId", source = "id")
    ApprovalInstanceDTO toInstanceDto(ProcessInstanceDTO instance);

    @Mapping(target = "seq", source = "seq")
    @Mapping(target = "nodeKey", source = "raw.nodeKey")
    @Mapping(target = "nodeName", source = "raw.nodeName")
    @Mapping(target = "action", source = "raw.action")
    @Mapping(target = "operatorId", source = "raw.operatorId")
    @Mapping(target = "operatorName", source = "operatorName")
    @Mapping(target = "comment", source = "raw.comment")
    @Mapping(target = "attachmentIds", source = "raw.attachments")
    @Mapping(target = "formSnapshot", source = "raw.formSnapshot")
    @Mapping(target = "occurredAt", source = "raw.occurredAt")
    @Mapping(target = "origin", source = "raw.origin")
    ApprovalTimelineItem toTimelineItem(int seq, ApprovalCenterService.RawItem raw, String operatorName);
}
