package com.eaio.oa.meeting;

import com.eaio.common.api.PageResult;
import com.eaio.oa.api.dto.MeetingRoomDTO;
import com.eaio.oa.api.dto.MeetingRoomQuery;
import com.eaio.oa.api.dto.MeetingRoomSaveCmd;
import com.eaio.oa.api.dto.OaIdCmd;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/oa/meetingRoom")
@ConditionalOnProperty(name = "spring.datasource.url")
public class MeetingRoomController {

    private final MeetingRoomService roomService;

    public MeetingRoomController(MeetingRoomService roomService) {
        this.roomService = roomService;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('oa:meetingRoom:list')")
    public PageResult<MeetingRoomDTO> getPage(@RequestBody(required = false) MeetingRoomQuery query) {
        return roomService.page(query);
    }

    @PostMapping("/Save")
    @PreAuthorize("hasAnyAuthority('oa:meetingRoom:create','oa:meetingRoom:edit')")
    public MeetingRoomDTO save(@RequestBody MeetingRoomSaveCmd cmd) {
        return roomService.save(cmd);
    }

    @PostMapping("/Delete")
    @PreAuthorize("hasAuthority('oa:meetingRoom:delete')")
    public void delete(@RequestBody OaIdCmd cmd) {
        roomService.delete(cmd == null ? null : cmd.id());
    }
}
