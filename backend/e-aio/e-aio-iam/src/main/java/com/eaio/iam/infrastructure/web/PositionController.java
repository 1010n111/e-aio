package com.eaio.iam.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.iam.api.dto.OrgPositionAssignCmd;
import com.eaio.iam.api.dto.OrgPositionUnassignCmd;
import com.eaio.iam.api.dto.PositionDTO;
import com.eaio.iam.api.dto.PositionIdCmd;
import com.eaio.iam.api.dto.PositionQuery;
import com.eaio.iam.api.dto.PositionSaveCmd;
import com.eaio.iam.application.person.PositionServiceImpl;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/iam/position")
@ConditionalOnProperty(name = "spring.datasource.url")
public class PositionController {

    private final PositionServiceImpl positionService;

    public PositionController(PositionServiceImpl positionService) {
        this.positionService = positionService;
    }

    @PostMapping("/Get")
    @PreAuthorize("hasAuthority('iam:position:list')")
    public PositionDTO get(@Valid @RequestBody PositionIdCmd cmd) {
        return positionService.get(cmd.id());
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('iam:position:list')")
    public PageResult<PositionDTO> getPage(@RequestBody(required = false) PositionQuery query) {
        return positionService.getPage(query);
    }

    @PostMapping("/Add")
    @PreAuthorize("hasAuthority('iam:position:add')")
    public long add(@Valid @RequestBody PositionSaveCmd cmd) {
        return positionService.add(cmd);
    }

    @PostMapping("/Up")
    @PreAuthorize("hasAuthority('iam:position:up')")
    public void up(@Valid @RequestBody PositionSaveCmd cmd) {
        positionService.up(cmd);
    }

    @PostMapping("/Del")
    @PreAuthorize("hasAuthority('iam:position:del')")
    public void del(@Valid @RequestBody PositionIdCmd cmd) {
        positionService.del(cmd.id());
    }

    @PostMapping("/Assign")
    @PreAuthorize("hasAuthority('iam:position:up')")
    public long assign(@Valid @RequestBody OrgPositionAssignCmd cmd) {
        return positionService.assign(cmd);
    }

    @PostMapping("/Unassign")
    @PreAuthorize("hasAuthority('iam:position:up')")
    public void unassign(@Valid @RequestBody OrgPositionUnassignCmd cmd) {
        positionService.unassign(cmd);
    }
}
