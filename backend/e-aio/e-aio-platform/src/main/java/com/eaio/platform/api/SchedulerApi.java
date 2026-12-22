package com.eaio.platform.api;

import java.util.Map;

import com.eaio.common.api.PageResult;
import com.eaio.platform.api.dto.JobDefinition;
import com.eaio.platform.api.dto.JobRunDTO;
import com.eaio.platform.api.dto.JobRunQuery;

public interface SchedulerApi {

    void register(JobDefinition definition);

    long trigger(String jobCode, Map<String, String> params);

    void pause(String jobCode);

    void resume(String jobCode);

    PageResult<JobRunDTO> listRuns(JobRunQuery query);
}
