package com.eaio.workflow.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.workflow.api.dto.OutboxEventDTO;
import com.eaio.workflow.api.dto.OutboxEventQuery;
import com.eaio.workflow.api.dto.WorkflowOutboxIdCmd;
import com.eaio.workflow.application.outbox.WorkflowOutboxService;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/workflow/event")
@ConditionalOnProperty(name = "spring.datasource.url")
public class WorkflowEventController {

    private final WorkflowOutboxService outboxService;

    public WorkflowEventController(WorkflowOutboxService outboxService) {
        this.outboxService = outboxService;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('workflow:event:list')")
    public PageResult<OutboxEventDTO> getPage(@RequestBody(required = false) OutboxEventQuery query) {
        return outboxService.getPage(query);
    }

    @PostMapping("/Retry")
    @PreAuthorize("hasAuthority('workflow:event:retry')")
    public void retry(@Valid @RequestBody WorkflowOutboxIdCmd cmd) {
        outboxService.retry(cmd.id());
    }
}
