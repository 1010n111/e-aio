package com.eaio.iam.infrastructure.web;

import com.eaio.iam.api.dto.IdpLdapDTO;
import com.eaio.iam.api.dto.IdpLdapSaveCmd;
import com.eaio.iam.api.dto.IdpLdapSyncCmd;
import com.eaio.iam.api.dto.IdpLdapSyncResult;
import com.eaio.iam.api.dto.IdpLdapTestCmd;
import com.eaio.iam.api.dto.IdpSsoDTO;
import com.eaio.iam.api.dto.IdpSsoIdCmd;
import com.eaio.iam.api.dto.IdpSsoSaveCmd;
import com.eaio.iam.api.dto.IdpSsoTestCmd;
import com.eaio.iam.api.dto.SimpleIdCmd;
import com.eaio.iam.application.idp.IdpServiceImpl;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/iam/idp")
@ConditionalOnProperty(name = "spring.datasource.url")
public class IdpController {

    private final IdpServiceImpl idpService;

    public IdpController(IdpServiceImpl idpService) {
        this.idpService = idpService;
    }

    @PostMapping("/ListSso")
    @PreAuthorize("hasAuthority('iam:idp:list')")
    public List<IdpSsoDTO> listSso() {
        return idpService.listSso();
    }

    @PostMapping("/SaveSso")
    @PreAuthorize("hasAuthority('iam:idp:save')")
    public long saveSso(@Valid @RequestBody IdpSsoSaveCmd cmd) {
        return idpService.saveSso(cmd);
    }

    @PostMapping("/DelSso")
    @PreAuthorize("hasAuthority('iam:idp:save')")
    public void delSso(@Valid @RequestBody IdpSsoIdCmd cmd) {
        idpService.delSso(cmd.id());
    }

    @PostMapping("/TestSso")
    @PreAuthorize("hasAuthority('iam:idp:test')")
    public Map<String, Object> testSso(@Valid @RequestBody IdpSsoTestCmd cmd) {
        return idpService.testSso(cmd.id());
    }

    @PostMapping("/ListLdap")
    @PreAuthorize("hasAuthority('iam:idp:list')")
    public List<IdpLdapDTO> listLdap() {
        return idpService.listLdap();
    }

    @PostMapping("/SaveLdap")
    @PreAuthorize("hasAuthority('iam:idp:save')")
    public long saveLdap(@Valid @RequestBody IdpLdapSaveCmd cmd) {
        return idpService.saveLdap(cmd);
    }

    @PostMapping("/DelLdap")
    @PreAuthorize("hasAuthority('iam:idp:save')")
    public void delLdap(@Valid @RequestBody SimpleIdCmd cmd) {
        idpService.delLdap(cmd.id());
    }

    @PostMapping("/TestLdap")
    @PreAuthorize("hasAuthority('iam:idp:test')")
    public Map<String, Object> testLdap(@Valid @RequestBody IdpLdapTestCmd cmd) {
        return idpService.testLdap(cmd.id());
    }

    @PostMapping("/SyncLdap")
    @PreAuthorize("hasAuthority('iam:idp:test')")
    public IdpLdapSyncResult syncLdap(@Valid @RequestBody IdpLdapSyncCmd cmd) {
        return idpService.syncLdap(cmd.id());
    }
}
