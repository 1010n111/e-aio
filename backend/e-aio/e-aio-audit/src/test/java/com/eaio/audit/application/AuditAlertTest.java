package com.eaio.audit.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditErrorCode;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.audit.config.AuditProperties;
import com.eaio.audit.infrastructure.persistence.entity.AlertEntity;
import com.eaio.audit.infrastructure.persistence.entity.AlertRuleEntity;
import com.eaio.audit.infrastructure.persistence.mapper.AuditAlertMapper;
import com.eaio.audit.infrastructure.persistence.mapper.AuditAlertRuleMapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AuditAlertTest {

    @Test
    void rejectsArithmeticAndUnknownFunctionAtSave() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> AlertRuleValidator.validate("count(window=300s) + 1 > 20"));
        assertEquals(AuditErrorCode.AUDIT_ALERT_RULE_INVALID.getCode(), ex.getCode());
        assertThrows(BusinessException.class, () -> AlertRuleValidator.validate("event.action.length() > 0"));
    }

    @Test
    void countWindowAlertDeduplicatesWithinWindow() {
        AuditAlertRuleMapper ruleMapper = mock(AuditAlertRuleMapper.class);
        AuditAlertMapper alertMapper = mock(AuditAlertMapper.class);
        AlertRuleEntity rule = rule("AUDIT_EXPORT_BURST",
                "event.action == 'EXPORT' && count(window=300s) > 20", 300, "GLOBAL");
        when(ruleMapper.selectList(null)).thenReturn(List.of(rule));
        when(alertMapper.insertIfAbsent(any())).thenReturn(1);
        AuditAlertMatcher matcher = new AuditAlertMatcher(ruleMapper, alertMapper, new IdGenerator(1),
                new AuditProperties(), AuditAlertNotificationService.disabled());
        Instant now = Instant.parse("2026-12-21T02:00:00Z");
        for (int i = 0; i < 21; i++) {
            matcher.match(event(AuditAction.EXPORT, "GLOBAL", now, 1L));
        }
        ArgumentCaptor<AlertEntity> captor = ArgumentCaptor.forClass(AlertEntity.class);
        verify(alertMapper, times(1)).insertIfAbsent(captor.capture());
        assertEquals("AUDIT_EXPORT_BURST", captor.getValue().getRuleCode());
        assertEquals("OPEN", captor.getValue().getAckStatus());
    }

    @Test
    void offHoursGrantMatchesOnlyInShanghaiNight() {
        AuditAlertRuleMapper ruleMapper = mock(AuditAlertRuleMapper.class);
        AuditAlertMapper alertMapper = mock(AuditAlertMapper.class);
        AlertRuleEntity rule = rule("AUDIT_OFFHOURS_GRANT",
                "event.action in ['GRANT','REVOKE'] && hourOfDay(occurredAt,'Asia/Shanghai') in [0,1,2,3,4,5,22,23]",
                null, "PERM:GLOBAL");
        when(ruleMapper.selectList(null)).thenReturn(List.of(rule));
        when(alertMapper.insertIfAbsent(any())).thenReturn(1);
        AuditAlertMatcher matcher = new AuditAlertMatcher(ruleMapper, alertMapper, new IdGenerator(1),
                new AuditProperties(), AuditAlertNotificationService.disabled());
        Instant night = ZonedDateTime.of(2026, 12, 21, 3, 0, 0, 0, ZoneOffset.ofHours(8)).toInstant();
        matcher.match(event(AuditAction.GRANT, "PERM:GLOBAL", night, 7L));
        Instant day = ZonedDateTime.of(2026, 12, 21, 13, 0, 0, 0, ZoneOffset.ofHours(8)).toInstant();
        matcher.match(event(AuditAction.GRANT, "PERM:GLOBAL", day, 7L));
        verify(alertMapper, times(1)).insertIfAbsent(any());
    }

    private static AlertRuleEntity rule(String code, String expr, Integer window, String scope) {
        AlertRuleEntity rule = new AlertRuleEntity();
        rule.setRuleCode(code);
        rule.setRuleName(code);
        rule.setEnabled(true);
        rule.setLevel(1);
        rule.setScope(scope);
        rule.setMatchExpr(expr);
        rule.setWindowSeconds(window);
        return rule;
    }

    private static AuditEventCmd event(AuditAction action, String chainKey, Instant at, Long operatorId) {
        return new AuditEventCmd(UUID.randomUUID(), chainKey, at, operatorId, "u", 1L, "iam", action,
                "user_role", "1", "test", Map.of(), Map.of(), AuditResult.SUCCESS, null, null, null,
                null, "/api/test", 1, null, AuditSource.ASYNC);
    }
}
