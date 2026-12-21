package com.eaio.audit.infrastructure.web;

import com.eaio.audit.api.dto.AuditArchiveDTO;
import com.eaio.audit.api.dto.AuditEventQuery;
import com.eaio.audit.application.AuditArchiveService;
import com.eaio.common.api.PageResult;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/audit/archive")
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditArchiveController {
    private final AuditArchiveService archiveService;

    public AuditArchiveController(AuditArchiveService archiveService) {
        this.archiveService = archiveService;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('audit:archive:list')")
    public PageResult<AuditArchiveDTO> getPage(@RequestBody(required = false) AuditEventQuery query) {
        return archiveService.getPage(query);
    }
}
