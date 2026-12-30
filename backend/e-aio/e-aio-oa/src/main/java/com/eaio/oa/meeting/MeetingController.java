package com.eaio.oa.meeting;

import com.eaio.common.api.PageResult;
import com.eaio.oa.api.dto.MeetingBookCmd;
import com.eaio.oa.api.dto.MeetingBookingDTO;
import com.eaio.oa.api.dto.MeetingPageQuery;
import com.eaio.oa.api.dto.MeetingTimelineDTO;
import com.eaio.oa.api.dto.MeetingTimelineQuery;
import com.eaio.oa.api.dto.OaIdCmd;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/oa/meeting")
@ConditionalOnProperty(name = "spring.datasource.url")
public class MeetingController {

    private final MeetingService meetingService;

    public MeetingController(MeetingService meetingService) {
        this.meetingService = meetingService;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('oa:meeting:list')")
    public PageResult<MeetingBookingDTO> getPage(@RequestBody(required = false) MeetingPageQuery query) {
        return meetingService.page(query);
    }

    @PostMapping("/Get")
    @PreAuthorize("hasAuthority('oa:meeting:list')")
    public MeetingBookingDTO get(@RequestBody OaIdCmd cmd) {
        return meetingService.get(cmd == null ? null : cmd.id());
    }

    @PostMapping("/GetTimeline")
    @PreAuthorize("hasAuthority('oa:meeting:list')")
    public MeetingTimelineDTO getTimeline(@RequestBody MeetingTimelineQuery query) {
        return meetingService.timeline(query);
    }

    @PostMapping("/Book")
    @PreAuthorize("hasAuthority('oa:meeting:book')")
    public MeetingBookingDTO book(@RequestBody MeetingBookCmd cmd) {
        return meetingService.book(cmd);
    }

    @PostMapping("/Cancel")
    @PreAuthorize("hasAuthority('oa:meeting:cancel') or @meetingService.isOrganizer(#cmd.id())")
    public void cancel(@RequestBody OaIdCmd cmd) {
        meetingService.cancel(cmd == null ? null : cmd.id());
    }
}
