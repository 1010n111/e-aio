package com.eaio.workflow.infrastructure.web;

import java.util.List;

import com.eaio.common.api.PageResult;
import com.eaio.workflow.api.dto.InstanceIdCmd;
import com.eaio.workflow.api.dto.TaskAddSignCmd;
import com.eaio.workflow.api.dto.TaskCompleteCmd;
import com.eaio.workflow.api.dto.TaskCompleteResult;
import com.eaio.workflow.api.dto.TaskDTO;
import com.eaio.workflow.api.dto.TaskIdCmd;
import com.eaio.workflow.api.dto.TaskQuery;
import com.eaio.workflow.api.dto.TaskStatsDTO;
import com.eaio.workflow.api.dto.TaskStatsQuery;
import com.eaio.workflow.api.dto.TaskTransferCmd;
import com.eaio.workflow.application.instance.TaskAppService;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/workflow")
@ConditionalOnProperty(name = "spring.datasource.url")
public class TaskController {

    private final TaskAppService service;

    public TaskController(TaskAppService service) {
        this.service = service;
    }

    @PostMapping("/task/GetPending")
    @PreAuthorize("hasAuthority('workflow:task:list')")
    public PageResult<TaskDTO> getPending(@RequestBody(required = false) TaskQuery query) {
        return service.getPending(query);
    }

    @PostMapping("/task/GetDone")
    @PreAuthorize("hasAuthority('workflow:task:done')")
    public PageResult<TaskDTO> getDone(@RequestBody(required = false) TaskQuery query) {
        return service.getDone(query);
    }

    @PostMapping("/task/GetByInstance")
    @PreAuthorize("hasAuthority('workflow:task:list')")
    public List<TaskDTO> getByInstance(@Valid @RequestBody InstanceIdCmd cmd) {
        return service.getByInstance(cmd.instanceId());
    }

    @PostMapping("/task/Get")
    @PreAuthorize("hasAuthority('workflow:task:list')")
    public TaskDTO get(@Valid @RequestBody TaskIdCmd cmd) {
        return service.get(cmd.taskId());
    }

    @PostMapping("/task/Complete")
    @PreAuthorize("hasAuthority('workflow:task:complete')")
    public TaskCompleteResult complete(@Valid @RequestBody TaskCompleteCmd cmd) {
        return service.complete(cmd);
    }

    @PostMapping("/task/Transfer")
    @PreAuthorize("hasAuthority('workflow:task:transfer')")
    public void transfer(@Valid @RequestBody TaskTransferCmd cmd) {
        service.transfer(cmd);
    }

    @PostMapping("/task/AddSign")
    @PreAuthorize("hasAuthority('workflow:task:addsign')")
    public void addSign(@Valid @RequestBody TaskAddSignCmd cmd) {
        service.addSign(cmd);
    }

    @PostMapping("/task/Urge")
    @PreAuthorize("hasAuthority('workflow:task:urge')")
    public void urge(@Valid @RequestBody TaskIdCmd cmd) {
        service.urge(cmd.taskId());
    }

    @PostMapping("/stats/Get")
    @PreAuthorize("hasAuthority('workflow:stats:view')")
    public TaskStatsDTO stats(@RequestBody(required = false) TaskStatsQuery query) {
        return service.stats(query);
    }
}
