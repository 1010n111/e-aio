package com.eaio.mdm.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.mdm.api.dto.DuplicateCandidateDTO;
import com.eaio.mdm.api.dto.DuplicateDetectCmd;
import com.eaio.mdm.api.dto.MasterDataCreateCmd;
import com.eaio.mdm.api.dto.MasterDataDTO;
import com.eaio.mdm.api.dto.MasterDataHistoryDTO;
import com.eaio.mdm.api.dto.MasterDataIdCmd;
import com.eaio.mdm.api.dto.MasterDataInstanceIdCmd;
import com.eaio.mdm.api.dto.MasterDataLifecycleCmd;
import com.eaio.mdm.api.dto.MasterDataMergeCmd;
import com.eaio.mdm.api.dto.MasterDataMergeResultDTO;
import com.eaio.mdm.api.dto.MasterDataQuery;
import com.eaio.mdm.api.dto.MasterDataSubmitCmd;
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

    @PostMapping("/instance/Submit")
    @PreAuthorize("hasAuthority('mdm:instance:submit')")
    public MasterDataDTO submit(@Valid @RequestBody MasterDataSubmitCmd cmd) {
        return instanceService.maskSensitive(instanceService.submit(cmd.instanceId(), cmd.comment()));
    }

    @PostMapping("/instance/Disable")
    @PreAuthorize("hasAuthority('mdm:instance:disable')")
    public MasterDataDTO disable(@Valid @RequestBody MasterDataLifecycleCmd cmd) {
        return instanceService.maskSensitive(instanceService.disable(cmd.instanceId(), cmd.reason()));
    }

    @PostMapping("/instance/Enable")
    @PreAuthorize("hasAuthority('mdm:instance:enable')")
    public MasterDataDTO enable(@Valid @RequestBody MasterDataInstanceIdCmd cmd) {
        return instanceService.maskSensitive(instanceService.enable(cmd.instanceId()));
    }

    @PostMapping("/instance/Archive")
    @PreAuthorize("hasAuthority('mdm:instance:archive')")
    public MasterDataDTO archive(@Valid @RequestBody MasterDataLifecycleCmd cmd) {
        return instanceService.maskSensitive(instanceService.archive(cmd.instanceId(), cmd.reason()));
    }

    @PostMapping("/instance/Del")
    @PreAuthorize("hasAuthority('mdm:instance:del')")
    public void delete(@Valid @RequestBody MasterDataInstanceIdCmd cmd) {
        instanceService.delete(cmd.instanceId());
    }

    @PostMapping("/instance/DetectDuplicates")
    @PreAuthorize("hasAuthority('mdm:dedup:detect')")
    public List<DuplicateCandidateDTO> detectDuplicates(@Valid @RequestBody DuplicateDetectCmd cmd) {
        return instanceService.detectDuplicates(cmd);
    }

    @PostMapping("/instance/Merge")
    @PreAuthorize("hasAuthority('mdm:instance:merge')")
    public MasterDataMergeResultDTO merge(@Valid @RequestBody MasterDataMergeCmd cmd) {
        return instanceService.merge(cmd);
    }
}
