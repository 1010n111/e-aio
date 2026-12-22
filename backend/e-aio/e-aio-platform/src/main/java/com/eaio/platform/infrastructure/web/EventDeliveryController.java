package com.eaio.platform.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.platform.api.dto.EventDeliveryDTO;
import com.eaio.platform.api.dto.EventDeliveryQuery;
import com.eaio.platform.api.dto.EventIdCmd;
import com.eaio.platform.application.event.EventDeliveryAppService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class EventDeliveryController {

    private final EventDeliveryAppService service;

    public EventDeliveryController(EventDeliveryAppService service) {
        this.service = service;
    }

    @PostMapping("/platform/eventDelivery/GetPage")
    @PreAuthorize("hasAuthority('platform:eventDelivery:list')")
    public PageResult<EventDeliveryDTO> getPage(@RequestBody(required = false) EventDeliveryQuery query) {
        return service.page(query);
    }

    @PostMapping("/platform/eventDelivery/Get")
    @PreAuthorize("hasAuthority('platform:eventDelivery:list')")
    public EventDeliveryDTO get(@Valid @RequestBody EventIdCmd cmd) {
        return service.byEventId(cmd.eventId());
    }

    @PostMapping("/platform/eventDelivery/Replay")
    @PreAuthorize("hasAuthority('platform:eventDelivery:replay')")
    public EventDeliveryDTO replay(@Valid @RequestBody EventIdCmd cmd) {
        return service.replay(cmd.eventId());
    }
}
