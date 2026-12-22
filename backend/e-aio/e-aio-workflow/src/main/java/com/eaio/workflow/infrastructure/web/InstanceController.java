package com.eaio.workflow.infrastructure.web;

import java.util.List;

import com.eaio.common.api.PageResult;
import com.eaio.workflow.api.dto.InstanceActionCmd;
import com.eaio.workflow.api.dto.InstanceIdCmd;
import com.eaio.workflow.api.dto.ProcessActionDTO;
import com.eaio.workflow.api.dto.ProcessInstanceDTO;
import com.eaio.workflow.api.dto.ProcessInstanceQuery;
import com.eaio.workflow.api.dto.ProcessSource;
import com.eaio.workflow.api.dto.ProcessStartCmd;
import com.eaio.workflow.application.instance.InstanceAppService;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/workflow/instance")
@ConditionalOnProperty(name = "spring.datasource.url")
public class InstanceController {

    private final InstanceAppService service;

    public InstanceController(InstanceAppService service) {
        this.service = service;
    }

    @PostMapping("/Start")
    @PreAuthorize("hasAuthority('workflow:instance:start')")
    public ProcessInstanceDTO start(@Valid @RequestBody ProcessStartCmd cmd) {
        ProcessStartCmd direct = new ProcessStartCmd(cmd.defKey(), cmd.defVersion(), cmd.bizType(), cmd.bizId(),
                cmd.title(), cmd.summary(), cmd.bizUrl(), ProcessSource.DIRECT, cmd.variables(), cmd.formData());
        long id = service.start(direct);
        return service.get(id);
    }

    @PostMapping("/Get")
    @PreAuthorize("hasAuthority('workflow:instance:query')")
    public ProcessInstanceDTO get(@Valid @RequestBody InstanceIdCmd cmd) {
        return service.get(cmd.instanceId());
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('workflow:instance:list')")
    public PageResult<ProcessInstanceDTO> getPage(@RequestBody(required = false) ProcessInstanceQuery query) {
        return service.getPage(query);
    }

    @PostMapping("/Suspend")
    @PreAuthorize("hasAuthority('workflow:instance:suspend')")
    public ProcessInstanceDTO suspend(@Valid @RequestBody InstanceActionCmd cmd) {
        service.suspend(cmd.instanceId(), cmd.reason());
        return service.get(cmd.instanceId());
    }

    @PostMapping("/Resume")
    @PreAuthorize("hasAuthority('workflow:instance:resume')")
    public ProcessInstanceDTO resume(@Valid @RequestBody InstanceIdCmd cmd) {
        service.resume(cmd.instanceId());
        return service.get(cmd.instanceId());
    }

    @PostMapping("/Terminate")
    @PreAuthorize("hasAuthority('workflow:instance:terminate')")
    public ProcessInstanceDTO terminate(@Valid @RequestBody InstanceActionCmd cmd) {
        service.terminate(cmd.instanceId(), cmd.reason());
        return service.get(cmd.instanceId());
    }

    @PostMapping("/Withdraw")
    @PreAuthorize("hasAuthority('workflow:instance:withdraw')")
    public ProcessInstanceDTO withdraw(@Valid @RequestBody InstanceActionCmd cmd) {
        service.withdraw(cmd.instanceId(), cmd.reason());
        return service.get(cmd.instanceId());
    }

    @PostMapping("/GetTimeline")
    @PreAuthorize("hasAuthority('workflow:instance:query')")
    public List<ProcessActionDTO> getTimeline(@Valid @RequestBody InstanceIdCmd cmd) {
        return service.getTimeline(cmd.instanceId());
    }
}
