package com.eaio.mdm.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.mdm.api.dto.MasterDataCreateCmd;
import com.eaio.mdm.api.dto.MasterDataDTO;
import com.eaio.mdm.api.dto.MasterDataHistoryDTO;
import com.eaio.mdm.api.dto.MasterDataIdCmd;
import com.eaio.mdm.api.dto.MasterDataQuery;
import com.eaio.mdm.api.dto.MasterDataUpdateCmd;
import com.eaio.mdm.api.dto.MasterDataUpdateResultDTO;
import com.eaio.mdm.application.instance.MdmInstanceService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/mdm")
@ConditionalOnProperty(name = "spring.datasource.url")
public class MdmInstanceController {

    private final MdmInstanceService instanceService;

    public MdmInstanceController(MdmInstanceService instanceService) {
        this.instanceService = instanceService;
    }

    @PostMapping("/instance/GetPage")
    @PreAuthorize("hasAuthority('mdm:instance:list')")
    public PageResult<MasterDataDTO> page(@RequestBody(required = false) MasterDataQuery query) {
        PageResult<MasterDataDTO> result = instanceService.getPage(query);
        List<MasterDataDTO> masked = result.getRecords().stream()
                .map(instanceService::maskSensitive).toList();
        return PageResult.from(result.getPageNum(), result.getPageSize(), result.getTotal(), masked);
    }

    @PostMapping("/instance/Get")
    @PreAuthorize("hasAuthority('mdm:instance:view')")
    public MasterDataDTO get(@Valid @RequestBody MasterDataIdCmd cmd) {
        return instanceService.maskSensitive(instanceService.get(cmd.id()));
    }

    @PostMapping("/instance/Add")
    @PreAuthorize("hasAuthority('mdm:instance:add')")
    public MasterDataDTO add(@Valid @RequestBody MasterDataCreateCmd cmd) {
        return instanceService.maskSensitive(instanceService.create(cmd));
    }

    @PostMapping("/instance/Up")
    @PreAuthorize("hasAuthority('mdm:instance:up')")
    public MasterDataUpdateResultDTO update(@Valid @RequestBody MasterDataUpdateCmd cmd) {
        return instanceService.update(cmd);
    }

    @PostMapping("/instance/History")
    @PreAuthorize("hasAuthority('mdm:instance:view')")
    public List<MasterDataHistoryDTO> history(@Valid @RequestBody MasterDataIdCmd cmd) {
        return instanceService.history(cmd.id());
    }
}
