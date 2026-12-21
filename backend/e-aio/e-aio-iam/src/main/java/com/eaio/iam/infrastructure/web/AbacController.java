package com.eaio.iam.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.iam.api.dto.AbacPolicyDTO;
import com.eaio.iam.api.dto.AbacPolicyQuery;
import com.eaio.iam.api.dto.AbacPolicySaveCmd;
import com.eaio.iam.api.dto.AbacTestCmd;
import com.eaio.iam.api.dto.AbacTestResult;
import com.eaio.iam.api.dto.SimpleIdCmd;
import com.eaio.iam.application.abac.AbacServiceImpl;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/iam/abac")
@ConditionalOnProperty(name = "spring.datasource.url")
public class AbacController {

    private final AbacServiceImpl abacService;

    public AbacController(AbacServiceImpl abacService) {
        this.abacService = abacService;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('iam:abac:list')")
    public PageResult<AbacPolicyDTO> getPage(@RequestBody(required = false) AbacPolicyQuery query) {
        return abacService.getPage(query);
    }

    @PostMapping("/Add")
    @PreAuthorize("hasAuthority('iam:abac:add')")
    public long add(@Valid @RequestBody AbacPolicySaveCmd cmd) {
        return abacService.add(cmd);
    }

    @PostMapping("/Up")
    @PreAuthorize("hasAuthority('iam:abac:up')")
    public void up(@Valid @RequestBody AbacPolicySaveCmd cmd) {
        abacService.up(cmd);
    }

    @PostMapping("/Del")
    @PreAuthorize("hasAuthority('iam:abac:del')")
    public void del(@Valid @RequestBody SimpleIdCmd cmd) {
        abacService.del(cmd.id());
    }

    @PostMapping("/Test")
    @PreAuthorize("hasAuthority('iam:abac:test')")
    public AbacTestResult test(@RequestBody AbacTestCmd cmd) {
        return abacService.test(cmd);
    }
}
