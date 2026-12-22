package com.eaio.platform.infrastructure.web;

import java.util.List;

import com.eaio.common.api.PageResult;
import com.eaio.platform.api.dto.ParamDTO;
import com.eaio.platform.api.dto.ParamDelCmd;
import com.eaio.platform.api.dto.ParamGetCmd;
import com.eaio.platform.api.dto.ParamGroupCmd;
import com.eaio.platform.api.dto.ParamQuery;
import com.eaio.platform.api.dto.ParamSaveCmd;
import com.eaio.platform.api.dto.ParamWithSourceDTO;
import com.eaio.platform.application.ParamAppService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/platform/param")
public class ParamController {

    private final ParamAppService service;

    public ParamController(ParamAppService service) {
        this.service = service;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('platform:param:list')")
    public PageResult<ParamWithSourceDTO> getPage(@RequestBody(required = false) ParamQuery query) {
        return service.page(query);
    }

    @PostMapping("/Get")
    @PreAuthorize("hasAuthority('platform:param:get')")
    public ParamWithSourceDTO get(@Valid @RequestBody ParamGetCmd cmd) {
        return service.effective(cmd.paramKey(), cmd.paramLevel(), cmd.ownerId());
    }

    @PostMapping("/GetAll")
    @PreAuthorize("hasAuthority('platform:param:list')")
    public List<ParamWithSourceDTO> getAll(@Valid @RequestBody(required = false) ParamGroupCmd cmd) {
        return service.listByGroup(cmd == null ? null : cmd.paramGroup());
    }

    @PostMapping("/Add")
    @PreAuthorize("hasAuthority('platform:param:add')")
    public ParamDTO add(@Valid @RequestBody ParamSaveCmd cmd) {
        return service.add(cmd);
    }

    @PostMapping("/Up")
    @PreAuthorize("hasAuthority('platform:param:up')")
    public ParamDTO up(@Valid @RequestBody ParamSaveCmd cmd) {
        return service.up(cmd);
    }

    @PostMapping("/Del")
    @PreAuthorize("hasAuthority('platform:param:del')")
    public void del(@Valid @RequestBody ParamDelCmd cmd) {
        service.del(cmd.id(), cmd.version());
    }

    @PostMapping("/Refresh")
    @PreAuthorize("hasAuthority('platform:param:refresh')")
    public void refresh(@RequestBody(required = false) ParamGetCmd cmd) {
        service.refresh(cmd == null ? null : cmd.paramKey());
    }
}
