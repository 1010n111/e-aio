package com.eaio.audit.infrastructure.integration;

import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.LoginType;
import com.eaio.audit.api.dto.LoginAuditCmd;
import com.eaio.audit.api.dto.PermissionChangeCmd;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.LoginAuditEvent;
import com.eaio.iam.api.PermissionAuditEvent;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class IamAuditEventBridge {
    private final AuditApi auditApi;

    public IamAuditEventBridge(AuditApi auditApi) {
        this.auditApi = auditApi;
    }

    @EventListener
    public void onLogin(LoginAuditEvent event) {
        LoginType loginType = parseLoginType(event.loginType());
        AuditResult result = "SUCCESS".equals(event.result()) ? AuditResult.SUCCESS : AuditResult.FAILURE;
        auditApi.recordLogin(new LoginAuditCmd(parseUuid(event.eventId()), null, event.occurredAt(), event.username(),
                event.userId(), loginType, result, event.failReason(), event.ip(), event.device(),
                event.sessionId(), event.userAgent(), event.traceId()));
    }

    @EventListener
    public void onPermission(PermissionAuditEvent event) {
        com.eaio.iam.api.dto.PermissionChangeCmd cmd = event.cmd();
        if (cmd == null) {
            return;
        }
        Long targetRoleId = "ROLE".equals(cmd.subjectType()) ? cmd.subjectId() : null;
        Long targetUserId = "USER".equals(cmd.subjectType()) ? cmd.subjectId() : null;
        auditApi.recordPermissionChange(new PermissionChangeCmd(UUID.randomUUID(), null,
                cmd.occurredAt() == null ? Instant.now() : cmd.occurredAt(), cmd.operatorId(),
                cmd.operatorId() == null ? null : String.valueOf(cmd.operatorId()), cmd.orgId(),
                targetUserId, targetRoleId, null, cmd.changeType(), cmd.subjectType(),
                cmd.subjectId() == null ? null : String.valueOf(cmd.subjectId()),
                parseMap(cmd.beforeJson()), parseMap(cmd.afterJson()), AuditResult.SUCCESS, null,
                cmd.changeType(), cmd.traceId(), null));
    }

    private static Map<String, Object> parseMap(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return JsonUtils.toMap(json);
        } catch (RuntimeException ex) {
            return Map.of("raw", json);
        }
    }

    private static LoginType parseLoginType(String value) {
        if (value == null) {
            return LoginType.PASSWORD;
        }
        try {
            return LoginType.valueOf(value);
        } catch (IllegalArgumentException ex) {
            return LoginType.PASSWORD;
        }
    }

    private static UUID parseUuid(String value) {
        if (value == null) {
            return UUID.randomUUID();
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            return UUID.randomUUID();
        }
    }
}
