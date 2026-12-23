package com.eaio.mdm.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.mdm.api.dto.MasterDataChangeDTO;
import com.eaio.mdm.api.dto.MasterDataChangeQuery;
import com.eaio.mdm.api.dto.MasterDataChangeWithdrawCmd;
import com.eaio.mdm.api.dto.MasterDataIdCmd;
import com.eaio.mdm.application.change.MdmChangeService;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/mdm")
@ConditionalOnProperty(name = "spring.datasource.url")
public class MdmChangeController {

    private final MdmChangeService changeService;

    public MdmChangeController(MdmChangeService changeService) {
        this.changeService = changeService;
    }

    @PostMapping("/change/GetPage")
    @PreAuthorize("hasAuthority('mdm:change:list')")
    public PageResult<MasterDataChangeDTO> page(@RequestBody(required = false) MasterDataChangeQuery query) {
        return changeService.getPage(query);
    }

    @PostMapping("/change/Get")
    @PreAuthorize("hasAuthority('mdm:change:view')")
    public MasterDataChangeDTO get(@Valid @RequestBody MasterDataIdCmd cmd) {
        return changeService.get(cmd.id());
    }

    @PostMapping("/change/Withdraw")
    @PreAuthorize("hasAuthority('mdm:change:withdraw')")
    public MasterDataChangeDTO withdraw(@Valid @RequestBody MasterDataChangeWithdrawCmd cmd) {
        return changeService.withdraw(cmd.id(), cmd.reason());
    }
}
