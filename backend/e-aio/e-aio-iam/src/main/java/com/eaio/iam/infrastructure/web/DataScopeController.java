package com.eaio.iam.infrastructure.web;

import com.eaio.iam.api.DataScopeApi;
import com.eaio.iam.api.dto.DataScopeResourceDTO;
import com.eaio.iam.api.dto.DataScopeResourceSaveCmd;
import com.eaio.iam.api.dto.DataScopeRuleDTO;
import com.eaio.iam.api.dto.DataScopeRuleIdCmd;
import com.eaio.iam.api.dto.DataScopeRuleSaveCmd;
import com.eaio.iam.api.dto.DataScopeRulesQuery;
import com.eaio.iam.application.rbac.DataScopeServiceImpl;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/iam/dataScope")
@ConditionalOnProperty(name = "spring.datasource.url")
public class DataScopeController {

    private final DataScopeApi dataScopeApi;
    private final DataScopeServiceImpl dataScopeService;

    public DataScopeController(DataScopeApi dataScopeApi, DataScopeServiceImpl dataScopeService) {
        this.dataScopeApi = dataScopeApi;
        this.dataScopeService = dataScopeService;
    }

    @PostMapping("/Rules")
    @PreAuthorize("hasAuthority('iam:dataScope:list')")
    public List<DataScopeRuleDTO> rules(@RequestBody(required = false) DataScopeRulesQuery query) {
        return dataScopeApi.rules(query == null ? null : query.roleId(), query == null ? null : query.userId());
    }

    @PostMapping("/Save")
    @PreAuthorize("hasAuthority('iam:dataScope:save')")
    public long save(@Valid @RequestBody DataScopeRuleSaveCmd cmd) {
        return dataScopeApi.save(cmd);
    }

    @PostMapping("/Del")
    @PreAuthorize("hasAuthority('iam:dataScope:del')")
    public void del(@Valid @RequestBody DataScopeRuleIdCmd cmd) {
        dataScopeApi.del(cmd.ruleId());
    }

    @PostMapping("/Resource")
    @PreAuthorize("hasAuthority('iam:dataScope:list')")
    public List<DataScopeResourceDTO> resource() {
        return dataScopeService.resources();
    }

    @PostMapping("/ResourceSave")
    @PreAuthorize("hasAuthority('iam:dataScope:save')")
    public long resourceSave(@Valid @RequestBody DataScopeResourceSaveCmd cmd) {
        return dataScopeService.saveResource(cmd);
    }
}
