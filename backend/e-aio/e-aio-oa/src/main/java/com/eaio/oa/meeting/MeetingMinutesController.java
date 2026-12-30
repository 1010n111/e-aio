package com.eaio.oa.meeting;

import com.eaio.oa.api.dto.MeetingMinutesDTO;
import com.eaio.oa.api.dto.MinutesPublishCmd;
import com.eaio.oa.api.dto.MinutesSaveCmd;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/oa/meetingMinutes")
@ConditionalOnProperty(name = "spring.datasource.url")
public class MeetingMinutesController {

    private final MinutesService minutesService;

    public MeetingMinutesController(MinutesService minutesService) {
        this.minutesService = minutesService;
    }

    @PostMapping("/Get")
    @PreAuthorize("hasAuthority('oa:meeting:list')")
    public MeetingMinutesDTO get(@RequestBody MinutesGetCmd cmd) {
        return minutesService.get(cmd == null ? null : cmd.bookingId());
    }

    @PostMapping("/Save")
    @PreAuthorize("hasAuthority('oa:meeting:minutes') or @minutesService.isOrganizer(#cmd.bookingId())")
    public MeetingMinutesDTO save(@RequestBody MinutesSaveCmd cmd) {
        return minutesService.save(cmd);
    }

    @PostMapping("/Publish")
    @PreAuthorize("hasAuthority('oa:meeting:minutes') or @minutesService.isOrganizer(#cmd.bookingId())")
    public MeetingMinutesDTO publish(@RequestBody MinutesPublishCmd cmd) {
        return minutesService.publish(cmd);
    }
}
