package com.eaio.audit.infrastructure.web;

import com.eaio.audit.api.AuditQueryApi;
import com.eaio.audit.api.dto.AuditEventDTO;
import com.eaio.audit.api.dto.AuditEventGetCmd;
import com.eaio.audit.api.dto.AuditEventQuery;
import com.eaio.audit.api.dto.AuditExportCmd;
import com.eaio.audit.api.dto.AuditStatsDTO;
import com.eaio.audit.api.dto.AuditStatsQuery;
import com.eaio.audit.api.dto.FinTrailDTO;
import com.eaio.audit.api.dto.LoginLogDTO;
import com.eaio.audit.api.dto.PermChangeDTO;
import com.eaio.common.api.PageResult;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/audit")
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditQueryController {
    private final AuditQueryApi queryApi;

    public AuditQueryController(AuditQueryApi queryApi) {
        this.queryApi = queryApi;
    }

    @PostMapping("/event/GetPage")
    @PreAuthorize("hasAuthority('audit:event:list')")
    public PageResult<AuditEventDTO> getPage(@RequestBody(required = false) AuditEventQuery query) {
        return queryApi.getPage(query);
    }

    @PostMapping("/event/Get")
    @PreAuthorize("hasAuthority('audit:event:detail')")
    public AuditEventDTO get(@RequestBody AuditEventGetCmd cmd) {
        return queryApi.get(cmd.id(), cmd.occurredAt());
    }

    @PostMapping("/event/Stats")
    @PreAuthorize("hasAuthority('audit:event:list')")
    public List<AuditStatsDTO> stats(@RequestBody(required = false) AuditStatsQuery query) {
        return queryApi.stats(query);
    }

    @PostMapping("/event/Export")
    @PreAuthorize("hasAuthority('audit:event:export')")
    public String export(@RequestBody AuditExportCmd cmd) {
        return queryApi.export(cmd);
    }

    @PostMapping("/login/GetPage")
    @PreAuthorize("hasAuthority('audit:login:list')")
    public PageResult<LoginLogDTO> loginPage(@RequestBody(required = false) AuditEventQuery query) {
        return queryApi.getLoginPage(query);
    }

    @PostMapping("/perm/GetPage")
    @PreAuthorize("hasAuthority('audit:perm:list')")
    public PageResult<PermChangeDTO> permPage(@RequestBody(required = false) AuditEventQuery query) {
        return queryApi.getPermChangePage(query);
    }

    @PostMapping("/fin/GetPage")
    @PreAuthorize("hasAuthority('audit:fin:list')")
    public PageResult<FinTrailDTO> finPage(@RequestBody(required = false) AuditEventQuery query) {
        return queryApi.getFinTrailPage(query);
    }
}
