package com.eaio.portal.web;

import com.eaio.common.api.PageResult;
import com.eaio.portal.api.NotifyApi;
import com.eaio.portal.api.dto.NotifyIdCmd;
import com.eaio.portal.api.dto.NotifySendCmd;
import com.eaio.portal.api.dto.NotifyTaskDTO;
import com.eaio.portal.api.dto.NotifyTaskQuery;
import com.eaio.portal.notify.NotifyServiceImpl;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnProperty(name = "spring.datasource.url")
@RequestMapping("/portal/notify")
public class NotifyController {

    private final NotifyServiceImpl notifyService;
    private final NotifyApi notifyApi;

    public NotifyController(NotifyServiceImpl notifyService, NotifyApi notifyApi) {
        this.notifyService = notifyService;
        this.notifyApi = notifyApi;
    }

    @PostMapping("/GetTaskPage")
    @PreAuthorize("hasAuthority('portal:notify:list')")
    public PageResult<NotifyTaskDTO> getTaskPage(@RequestBody(required = false) NotifyTaskQuery query) {
        return notifyService.getTaskPage(query);
    }

    @PostMapping("/Retry")
    @PreAuthorize("hasAuthority('portal:notify:retry')")
    public void retry(@RequestBody NotifyIdCmd cmd) {
        notifyService.retry(cmd == null ? null : cmd.id() == null ? 0L : cmd.id());
    }

    @PostMapping("/Send")
    @PreAuthorize("hasAuthority('portal:notify:send')")
    public long send(@RequestBody NotifySendCmd cmd) {
        return notifyApi.send(cmd);
    }
}
