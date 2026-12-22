package com.eaio.platform.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.platform.api.dto.JobCodeCmd;
import com.eaio.platform.api.dto.JobDTO;
import com.eaio.platform.api.dto.JobDelCmd;
import com.eaio.platform.api.dto.JobQuery;
import com.eaio.platform.api.dto.JobRunIdDTO;
import com.eaio.platform.api.dto.JobSaveCmd;
import com.eaio.platform.api.dto.JobTriggerCmd;
import com.eaio.platform.application.JobAppService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class JobController {

    private final JobAppService service;

    public JobController(JobAppService service) {
        this.service = service;
    }

    @PostMapping("/platform/job/GetPage")
    @PreAuthorize("hasAuthority('platform:job:list')")
    public PageResult<JobDTO> getPage(@RequestBody(required = false) JobQuery query) {
        return service.pageJobs(query);
    }

    @PostMapping("/platform/job/Get")
    @PreAuthorize("hasAuthority('platform:job:get')")
    public JobDTO get(@Valid @RequestBody JobCodeCmd cmd) {
        return service.jobByCode(cmd.jobCode());
    }

    @PostMapping("/platform/job/Add")
    @PreAuthorize("hasAuthority('platform:job:add')")
    public JobDTO add(@Valid @RequestBody JobSaveCmd cmd) {
        return service.addJob(cmd);
    }

    @PostMapping("/platform/job/Up")
    @PreAuthorize("hasAuthority('platform:job:up')")
    public JobDTO up(@Valid @RequestBody JobSaveCmd cmd) {
        return service.upJob(cmd);
    }

    @PostMapping("/platform/job/Del")
    @PreAuthorize("hasAuthority('platform:job:del')")
    public void del(@Valid @RequestBody JobDelCmd cmd) {
        service.delJob(cmd.jobCode(), cmd.version());
    }

    @PostMapping("/platform/job/Run")
    @PreAuthorize("hasAuthority('platform:job:run')")
    public JobRunIdDTO run(@Valid @RequestBody JobTriggerCmd cmd) {
        return new JobRunIdDTO(service.trigger(cmd.jobCode(), cmd.params()));
    }

    @PostMapping("/platform/job/Pause")
    @PreAuthorize("hasAuthority('platform:job:run')")
    public void pause(@Valid @RequestBody JobCodeCmd cmd) {
        service.pause(cmd.jobCode());
    }

    @PostMapping("/platform/job/Resume")
    @PreAuthorize("hasAuthority('platform:job:run')")
    public void resume(@Valid @RequestBody JobCodeCmd cmd) {
        service.resume(cmd.jobCode());
    }
}
