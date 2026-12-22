package com.eaio.platform.application;

import java.util.Map;

import com.eaio.common.api.PageResult;
import com.eaio.platform.api.SchedulerApi;
import com.eaio.platform.api.dto.JobDefinition;
import com.eaio.platform.api.dto.JobRunDTO;
import com.eaio.platform.api.dto.JobRunQuery;
import org.springframework.stereotype.Component;

@Component
public class SchedulerApiImpl implements SchedulerApi {

    private final JobAppService service;

    public SchedulerApiImpl(JobAppService service) {
        this.service = service;
    }

    @Override
    public void register(JobDefinition definition) {
        service.register(definition);
    }

    @Override
    public long trigger(String jobCode, Map<String, String> params) {
        return service.trigger(jobCode, params);
    }

    @Override
    public void pause(String jobCode) {
        service.pause(jobCode);
    }

    @Override
    public void resume(String jobCode) {
        service.resume(jobCode);
    }

    @Override
    public PageResult<JobRunDTO> listRuns(JobRunQuery query) {
        return service.pageRuns(query);
    }
}
