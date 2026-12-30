package com.eaio.oa.schedule;

import java.util.List;

import com.eaio.common.api.PageResult;
import com.eaio.oa.api.dto.OaIdCmd;
import com.eaio.oa.api.dto.ScheduleCalendarQuery;
import com.eaio.oa.api.dto.ScheduleDTO;
import com.eaio.oa.api.dto.SchedulePageQuery;
import com.eaio.oa.api.dto.ScheduleRespondCmd;
import com.eaio.oa.api.dto.ScheduleSaveCmd;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/oa/schedule")
@ConditionalOnProperty(name = "spring.datasource.url")
public class ScheduleController {

    private final ScheduleService scheduleService;

    public ScheduleController(ScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('oa:schedule:list')")
    public PageResult<ScheduleDTO> getPage(@RequestBody(required = false) SchedulePageQuery query) {
        return scheduleService.page(query);
    }

    @PostMapping("/GetCalendar")
    @PreAuthorize("hasAuthority('oa:schedule:list')")
    public List<ScheduleDTO> getCalendar(@RequestBody(required = false) ScheduleCalendarQuery query) {
        return scheduleService.calendar(query);
    }

    @PostMapping("/Get")
    @PreAuthorize("hasAuthority('oa:schedule:list')")
    public ScheduleDTO get(@RequestBody OaIdCmd cmd) {
        return scheduleService.get(cmd == null ? null : cmd.id());
    }

    @PostMapping("/Save")
    @PreAuthorize("hasAnyAuthority('oa:schedule:create','oa:schedule:edit')")
    public ScheduleDTO save(@RequestBody ScheduleSaveCmd cmd) {
        return scheduleService.save(cmd);
    }

    @PostMapping("/Delete")
    @PreAuthorize("hasAuthority('oa:schedule:delete')")
    public void delete(@RequestBody OaIdCmd cmd) {
        scheduleService.delete(cmd == null ? null : cmd.id());
    }

    @PostMapping("/Respond")
    @PreAuthorize("hasAuthority('oa:schedule:respond')")
    public void respond(@RequestBody ScheduleRespondCmd cmd) {
        scheduleService.respond(cmd);
    }
}
