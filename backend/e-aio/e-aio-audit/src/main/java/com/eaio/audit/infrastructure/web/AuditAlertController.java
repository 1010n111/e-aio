package com.eaio.audit.infrastructure.web;

import com.eaio.audit.api.AuditAlertApi;
import com.eaio.audit.api.dto.AuditAckCmd;
import com.eaio.audit.api.dto.AuditAlertDTO;
import com.eaio.audit.api.dto.AuditAlertRuleDTO;
import com.eaio.audit.api.dto.AuditEventQuery;
import com.eaio.common.api.PageResult;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/audit/alert")
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditAlertController {
    private final AuditAlertApi alertApi;

    public AuditAlertController(AuditAlertApi alertApi) {
        this.alertApi = alertApi;
    }

    @PostMapping("/ListRules")
    @PreAuthorize("hasAuthority('audit:alert:rule')")
    public List<AuditAlertRuleDTO> listRules() {
        return alertApi.listRules();
    }

    @PostMapping("/SaveRule")
    @PreAuthorize("hasAuthority('audit:alert:rule')")
    public Long saveRule(@RequestBody AuditAlertRuleDTO rule) {
        return alertApi.saveRule(rule);
    }

    @PostMapping("/ListAlerts")
    @PreAuthorize("hasAuthority('audit:alert:list')")
    public PageResult<AuditAlertDTO> listAlerts(@RequestBody(required = false) AuditEventQuery query) {
        return alertApi.listAlerts(query);
    }

    @PostMapping("/Ack")
    @PreAuthorize("hasAuthority('audit:alert:ack')")
    public void ack(@RequestBody AuditAckCmd cmd) {
        alertApi.ack(cmd.alertId(), cmd.remark());
    }
}
