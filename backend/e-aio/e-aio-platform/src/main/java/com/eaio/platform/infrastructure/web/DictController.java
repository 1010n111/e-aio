package com.eaio.platform.infrastructure.web;

import java.util.List;

import com.eaio.common.api.PageResult;
import com.eaio.platform.api.dto.DictDelCmd;
import com.eaio.platform.api.dto.DictGetCmd;
import com.eaio.platform.api.dto.DictItemDTO;
import com.eaio.platform.api.dto.DictItemQuery;
import com.eaio.platform.api.dto.DictItemSaveCmd;
import com.eaio.platform.api.dto.DictTypeCodeCmd;
import com.eaio.platform.api.dto.DictTypeDTO;
import com.eaio.platform.api.dto.DictTypeQuery;
import com.eaio.platform.api.dto.DictTypeSaveCmd;
import com.eaio.platform.application.DictAppService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DictController {

    private final DictAppService service;

    public DictController(DictAppService service) {
        this.service = service;
    }


    @PostMapping("/platform/dictType/GetPage")
    @PreAuthorize("hasAuthority('platform:dict:list')")
    public PageResult<DictTypeDTO> getTypePage(@RequestBody(required = false) DictTypeQuery query) {
        return service.pageTypes(query);
    }

    @PostMapping("/platform/dictType/Get")
    @PreAuthorize("hasAuthority('platform:dict:get')")
    public DictTypeDTO getType(@Valid @RequestBody DictGetCmd cmd) {
        return service.typeById(cmd.id());
    }

    @PostMapping("/platform/dictType/Add")
    @PreAuthorize("hasAuthority('platform:dict:add')")
    public DictTypeDTO addType(@Valid @RequestBody DictTypeSaveCmd cmd) {
        return service.addType(cmd);
    }

    @PostMapping("/platform/dictType/Up")
    @PreAuthorize("hasAuthority('platform:dict:up')")
    public DictTypeDTO upType(@Valid @RequestBody DictTypeSaveCmd cmd) {
        return service.upType(cmd);
    }

    @PostMapping("/platform/dictType/Del")
    @PreAuthorize("hasAuthority('platform:dict:del')")
    public void delType(@Valid @RequestBody DictDelCmd cmd) {
        service.delType(cmd.id(), cmd.version());
    }

    @PostMapping("/platform/dictType/Refresh")
    @PreAuthorize("hasAuthority('platform:dict:refresh')")
    public void refreshType(@Valid @RequestBody DictTypeCodeCmd cmd) {
        service.refresh(cmd.typeCode());
    }


    @PostMapping("/platform/dictItem/GetItems")
    @PreAuthorize("hasAuthority('platform:dict:get')")
    public List<DictItemDTO> getItems(@Valid @RequestBody DictTypeCodeCmd cmd) {
        return service.getItems(cmd.typeCode());
    }

    @PostMapping("/platform/dictItem/GetPage")
    @PreAuthorize("hasAuthority('platform:dict:list')")
    public PageResult<DictItemDTO> getItemPage(@RequestBody(required = false) DictItemQuery query) {
        return service.pageItems(query);
    }

    @PostMapping("/platform/dictItem/Add")
    @PreAuthorize("hasAuthority('platform:dict:add')")
    public DictItemDTO addItem(@Valid @RequestBody DictItemSaveCmd cmd) {
        return service.addItem(cmd);
    }

    @PostMapping("/platform/dictItem/Up")
    @PreAuthorize("hasAuthority('platform:dict:up')")
    public DictItemDTO upItem(@Valid @RequestBody DictItemSaveCmd cmd) {
        return service.upItem(cmd);
    }

    @PostMapping("/platform/dictItem/Del")
    @PreAuthorize("hasAuthority('platform:dict:del')")
    public void delItem(@Valid @RequestBody DictDelCmd cmd) {
        service.delItem(cmd.id(), cmd.version());
    }
}
