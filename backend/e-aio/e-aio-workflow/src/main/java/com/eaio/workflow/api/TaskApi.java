package com.eaio.workflow.api;

import java.util.List;

import com.eaio.common.api.PageResult;
import com.eaio.workflow.api.dto.TaskAddSignCmd;
import com.eaio.workflow.api.dto.TaskCompleteCmd;
import com.eaio.workflow.api.dto.TaskCompleteResult;
import com.eaio.workflow.api.dto.TaskDTO;
import com.eaio.workflow.api.dto.TaskQuery;
import com.eaio.workflow.api.dto.TaskStatsDTO;
import com.eaio.workflow.api.dto.TaskStatsQuery;
import com.eaio.workflow.api.dto.TaskTransferCmd;

public interface TaskApi {

    PageResult<TaskDTO> getPending(TaskQuery query);

    PageResult<TaskDTO> getDone(TaskQuery query);

    List<TaskDTO> getByInstance(long instanceId);

    TaskDTO get(long taskId);

    TaskCompleteResult complete(TaskCompleteCmd cmd);

    void transfer(TaskTransferCmd cmd);

    void addSign(TaskAddSignCmd cmd);

    void urge(long taskId);

    TaskStatsDTO stats(TaskStatsQuery query);
}
