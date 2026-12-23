package com.eaio.mdm.infrastructure.web;

import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.mdm.api.dto.MdQualityReportCmd;
import com.eaio.mdm.api.dto.MdQualityReportDTO;
import com.eaio.mdm.application.quality.MdmQualityService;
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
public class MdmQualityController {

    private final MdmQualityService qualityService;
    private final TenantCtxProvider tenantCtxProvider;

    public MdmQualityController(MdmQualityService qualityService, TenantCtxProvider tenantCtxProvider) {
        this.qualityService = qualityService;
        this.tenantCtxProvider = tenantCtxProvider;
    }

    @PostMapping("/quality/Report")
    @PreAuthorize("hasAuthority('mdm:quality:report')")
    public MdQualityReportDTO report(@Valid @RequestBody MdQualityReportCmd cmd) {
        return qualityService.qualityReport(cmd.typeCode(), tenantCtxProvider.currentOrgId().orElse(null));
    }
}
