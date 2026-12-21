package com.eaio.iam.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.iam.api.dto.AuthSessionDTO;
import com.eaio.iam.api.dto.SessionQuery;
import com.eaio.iam.api.dto.SessionRevokeCmd;
import com.eaio.iam.api.dto.SessionRevokeAllCmd;
import com.eaio.iam.application.auth.SessionServiceImpl;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/iam/session")
@ConditionalOnProperty(name = "spring.datasource.url")
public class SessionController {

    private final SessionServiceImpl sessionService;

    public SessionController(SessionServiceImpl sessionService) {
        this.sessionService = sessionService;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('iam:session:list')")
    public PageResult<AuthSessionDTO> getPage(@RequestBody(required = false) SessionQuery query) {
        return sessionService.getPage(query);
    }

    @PostMapping("/Revoke")
    @PreAuthorize("hasAuthority('iam:session:revoke')")
    public void revoke(@Valid @RequestBody SessionRevokeCmd cmd) {
        sessionService.revoke(cmd);
    }

    @PostMapping("/RevokeAll")
    @PreAuthorize("hasAuthority('iam:session:revoke')")
    public int revokeAll(@Valid @RequestBody SessionRevokeAllCmd cmd) {
        return sessionService.revokeAll(cmd);
    }
}
