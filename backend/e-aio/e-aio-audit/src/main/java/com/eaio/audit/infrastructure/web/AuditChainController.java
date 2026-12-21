package com.eaio.audit.infrastructure.web;

import com.eaio.audit.api.AuditChainApi;
import com.eaio.audit.api.dto.ChainRootDTO;
import com.eaio.audit.api.dto.ChainRootQueryCmd;
import com.eaio.audit.api.dto.ChainVerifyCmd;
import com.eaio.audit.api.dto.ChainVerifyResultDTO;
import com.eaio.audit.api.dto.ProofExportCmd;
import com.eaio.audit.api.dto.UnfreezeCmd;
import com.eaio.audit.application.AuditChainService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/audit")
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditChainController {
    private final AuditChainApi chainApi;
    private final AuditChainService chainService;

    public AuditChainController(AuditChainApi chainApi, AuditChainService chainService) {
        this.chainApi = chainApi;
        this.chainService = chainService;
    }

    @PostMapping("/chain/Verify")
    @PreAuthorize("hasAuthority('audit:chain:verify')")
    public ChainVerifyResultDTO verify(@RequestBody ChainVerifyCmd cmd) {
        return chainApi.verify(cmd);
    }

    @PostMapping("/chain/GetRoot")
    @PreAuthorize("hasAuthority('audit:chain:root')")
    public ChainRootDTO getRoot(@RequestBody ChainRootQueryCmd cmd) {
        return chainApi.latestRoot(cmd.chainKey());
    }

    @PostMapping("/chain/Unfreeze")
    @PreAuthorize("hasAuthority('audit:chain:verify')")
    public ChainVerifyResultDTO unfreeze(@RequestBody UnfreezeCmd cmd) {
        return chainService.unfreeze(cmd);
    }

    @PostMapping("/proof/Export")
    @PreAuthorize("hasAuthority('audit:proof:export')")
    public String exportProof(@RequestBody ProofExportCmd cmd) {
        return chainApi.exportProof(cmd);
    }
}
