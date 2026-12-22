package com.eaio.platform.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.platform.api.dto.JobRunDTO;
import com.eaio.platform.api.dto.JobRunIdCmd;
import com.eaio.platform.api.dto.JobRunIdDTO;
import com.eaio.platform.api.dto.JobRunQuery;
import com.eaio.platform.application.JobAppService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class JobRunController {

    private final JobAppService service;

    public JobRunController(JobAppService service) {
        this.service = service;
    }

    @PostMapping("/platform/jobRun/GetPage")
    @PreAuthorize("hasAuthority('platform:job:list')")
    public PageResult<JobRunDTO> getPage(@RequestBody(required = false) JobRunQuery query) {
        return service.pageRuns(query);
    }

    @PostMapping("/platform/jobRun/Get")
    @PreAuthorize("hasAuthority('platform:job:list')")
    public JobRunDTO get(@Valid @RequestBody JobRunIdCmd cmd) {
        return service.runById(cmd.runId());
    }

    @PostMapping("/platform/jobRun/Retry")
    @PreAuthorize("hasAuthority('platform:job:run')")
    public JobRunIdDTO retry(@Valid @RequestBody JobRunIdCmd cmd) {
        return new JobRunIdDTO(service.retryRun(cmd.runId()));
    }
}
