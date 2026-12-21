package com.eaio.iam.infrastructure.web;

import com.eaio.iam.api.SoDCheckApi;
import com.eaio.iam.api.dto.SoDExemptCmd;
import com.eaio.iam.api.dto.SoDExemptDTO;
import com.eaio.iam.api.dto.SoDRuleIdCmd;
import com.eaio.iam.api.dto.SoDRuleSaveCmd;
import com.eaio.iam.api.dto.SoDCheckCmd;
import com.eaio.iam.api.dto.SoDCheckResultDTO;
import com.eaio.iam.api.dto.SoDRuleDTO;
import com.eaio.iam.application.sod.SoDCheckServiceImpl;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/iam/sod")
@ConditionalOnProperty(name = "spring.datasource.url")
public class SoDController {

    private final SoDCheckApi soDCheckApi;
    private final SoDCheckServiceImpl soDCheckService;

    public SoDController(SoDCheckApi soDCheckApi, SoDCheckServiceImpl soDCheckService) {
        this.soDCheckApi = soDCheckApi;
        this.soDCheckService = soDCheckService;
    }

    @PostMapping("/ListRules")
    @PreAuthorize("hasAuthority('iam:sod:list')")
    public List<SoDRuleDTO> listRules() {
        return soDCheckApi.listRules();
    }

    @PostMapping("/Check")
    @PreAuthorize("hasAuthority('iam:sod:check')")
    public SoDCheckResultDTO check(@Valid @RequestBody SoDCheckCmd cmd) {
        return soDCheckApi.check(cmd.userId(), cmd.permissionCodes());
    }

    @PostMapping("/Save")
    @PreAuthorize("hasAuthority('iam:sod:save')")
    public long save(@Valid @RequestBody SoDRuleSaveCmd cmd) {
        return soDCheckService.saveRule(cmd);
    }

    @PostMapping("/Del")
    @PreAuthorize("hasAuthority('iam:sod:del')")
    public void del(@Valid @RequestBody SoDRuleIdCmd cmd) {
        soDCheckService.deleteRule(cmd.ruleId());
    }

    @PostMapping("/Exempt")
    @PreAuthorize("hasAuthority('iam:sod:exempt')")
    public SoDExemptDTO exempt(@Valid @RequestBody SoDExemptCmd cmd) {
        return soDCheckService.saveExemption(cmd);
    }
}
