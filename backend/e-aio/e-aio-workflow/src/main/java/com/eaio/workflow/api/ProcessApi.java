package com.eaio.workflow.api;

import java.util.List;

import com.eaio.common.api.PageResult;
import com.eaio.workflow.api.dto.ProcessActionDTO;
import com.eaio.workflow.api.dto.ProcessDefinitionDTO;
import com.eaio.workflow.api.dto.ProcessInstanceDTO;
import com.eaio.workflow.api.dto.ProcessInstanceQuery;
import com.eaio.workflow.api.dto.ProcessStartCmd;

public interface ProcessApi {

    long start(ProcessStartCmd cmd);

    ProcessDefinitionDTO getLatestPublishedDefinition(String defKey);

    ProcessInstanceDTO get(long instanceId);

    PageResult<ProcessInstanceDTO> getPage(ProcessInstanceQuery query);

    void suspend(long instanceId, String reason);

    void resume(long instanceId);

    void terminate(long instanceId, String reason);

    void withdraw(long instanceId, String reason);

    List<ProcessActionDTO> getTimeline(long instanceId);
}
