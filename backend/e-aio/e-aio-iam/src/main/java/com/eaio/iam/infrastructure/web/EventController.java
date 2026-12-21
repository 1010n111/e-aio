package com.eaio.iam.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.iam.api.dto.EventOutboxDTO;
import com.eaio.iam.api.dto.EventQuery;
import com.eaio.iam.api.dto.EventRetryCmd;
import com.eaio.iam.application.event.EventServiceImpl;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/iam/event")
@ConditionalOnProperty(name = "spring.datasource.url")
public class EventController {

    private final EventServiceImpl eventService;

    public EventController(EventServiceImpl eventService) {
        this.eventService = eventService;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('iam:event:list')")
    public PageResult<EventOutboxDTO> getPage(@RequestBody(required = false) EventQuery query) {
        return eventService.getPage(query);
    }

    @PostMapping("/Retry")
    @PreAuthorize("hasAuthority('iam:event:retry')")
    public void retry(@Valid @RequestBody EventRetryCmd cmd) {
        eventService.retry(cmd.eventId());
    }
}
