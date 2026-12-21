package com.eaio.audit.application;

import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditErrorCode;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.PermissionAuditApi;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.audit.api.dto.FinTrailCmd;
import com.eaio.audit.api.dto.LoginAuditCmd;
import com.eaio.audit.api.dto.PermissionChangeCmd;
import com.eaio.common.exception.BusinessException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditRecorder implements AuditApi, PermissionAuditApi {
    private static final Logger log = LoggerFactory.getLogger(AuditRecorder.class);

    private final AuditChainWriter writer;
    private AuditAlertMatcher alertMatcher;

    public AuditRecorder(AuditChainWriter writer) {
        this.writer = writer;
    }

    @Autowired(required = false)
    public void setAlertMatcher(AuditAlertMatcher alertMatcher) {
        this.alertMatcher = alertMatcher;
    }

    @Override
    @Transactional
    public void record(AuditEventCmd cmd) {
        if (cmd == null) {
            throw new BusinessException(AuditErrorCode.AUDIT_WRITE_ARGUMENT_INVALID, "审计事件不能为空");
        }
        try {
            writer.appendEvent(cmd);
            AlertMetrics.recordWrite(Instant.now(), true);
            afterCommit(() -> matchSafely(cmd));
        } catch (BusinessException ex) {
            AlertMetrics.recordWrite(Instant.now(), false);
            throw ex;
        } catch (RuntimeException ex) {
            AlertMetrics.recordWrite(Instant.now(), false);
            log.error("审计写入失败", ex);
            throw new BusinessException(AuditErrorCode.AUDIT_WRITE_BLOCKED, "审计写入失败，操作已阻断（强审计）", ex);
        }
    }

    @Override
    @Transactional
    public void recordBatch(List<AuditEventCmd> cmds) {
        if (cmds == null) {
            return;
        }
        List<AuditEventCmd> ordered = new ArrayList<>(cmds);
        ordered.sort(Comparator.comparing(c -> c.occurredAt() == null ? Instant.now() : c.occurredAt()));
        try {
            for (AuditEventCmd cmd : ordered) {
                writer.appendEvent(cmd);
                AlertMetrics.recordWrite(Instant.now(), true);
                afterCommit(() -> matchSafely(cmd));
            }
        } catch (BusinessException ex) {
            AlertMetrics.recordWrite(Instant.now(), false);
            throw ex;
        } catch (RuntimeException ex) {
            AlertMetrics.recordWrite(Instant.now(), false);
            log.error("审计批量写入失败", ex);
            throw new BusinessException(AuditErrorCode.AUDIT_WRITE_BLOCKED, "审计写入失败，操作已阻断（强审计）", ex);
        }
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private void matchSafely(AuditEventCmd cmd) {
        if (alertMatcher == null) {
            return;
        }
        try {
            alertMatcher.match(cmd);
        } catch (RuntimeException ex) {
            log.warn("审计告警匹配异常 eventUid={}: {}", cmd.eventUid(), ex.getMessage());
        }
    }

    @Override
    @Transactional
    public void recordLogin(LoginAuditCmd cmd) {
        try {
            writer.appendLogin(cmd.eventUid(), cmd.chainKey(), cmd.occurredAt(), cmd.username(), cmd.userId(),
                    cmd.loginType() == null ? null : cmd.loginType().name(),
                    cmd.result() == null ? AuditResult.SUCCESS.name() : cmd.result().name(),
                    cmd.failReason(), cmd.ip(), cmd.device(), cmd.sessionId(), cmd.traceId(), cmd.userAgent());
            AlertMetrics.recordWrite(Instant.now(), true);
        } catch (RuntimeException ex) {
            AlertMetrics.recordWrite(Instant.now(), false);
            log.error("登录审计写入失败", ex);
            throw new BusinessException(AuditErrorCode.AUDIT_WRITE_BLOCKED, "审计写入失败，操作已阻断（强审计）", ex);
        }
    }

    @Override
    @Transactional
    public void record(PermissionChangeCmd cmd) {
        recordPermissionChange(cmd);
    }

    @Override
    @Transactional
    public void recordPermissionChange(PermissionChangeCmd cmd) {
        try {
            writer.appendPermission(cmd.chainKey(), cmd.eventUid(), cmd.operatorId(), cmd.operatorName(),
                    cmd.orgId(), cmd.targetUserId(), cmd.targetRoleId(), cmd.targetOrgId(), cmd.changeType(),
                    cmd.objectType(), cmd.objectId(), cmd.beforeSnapshot(), cmd.afterSnapshot(),
                    cmd.result() == null ? AuditResult.SUCCESS.name() : cmd.result().name(),
                    cmd.errorCode(), cmd.summary(), cmd.traceId(), cmd.idempotencyKey(), AuditSource.SYNC.name());
            AlertMetrics.recordWrite(Instant.now(), true);
        } catch (RuntimeException ex) {
            AlertMetrics.recordWrite(Instant.now(), false);
            log.error("权限变更审计写入失败", ex);
            throw new BusinessException(AuditErrorCode.AUDIT_WRITE_BLOCKED, "审计写入失败，操作已阻断（强审计）", ex);
        }
    }

    @Override
    @Transactional
    public void recordFinTrail(FinTrailCmd cmd) {
        try {
            writer.appendFin(cmd.chainKey(), cmd.bizType() == null ? null : cmd.bizType().name(), cmd.bizId(),
                    cmd.period(), cmd.action(), cmd.amount(), cmd.currency(), cmd.orgId(), cmd.operatorId(),
                    cmd.operatorName(), cmd.summary(), cmd.detail(),
                    cmd.result() == null ? AuditResult.SUCCESS.name() : cmd.result().name(),
                    cmd.errorCode(), cmd.traceId(), AuditSource.SYNC.name());
            AlertMetrics.recordWrite(Instant.now(), true);
        } catch (RuntimeException ex) {
            AlertMetrics.recordWrite(Instant.now(), false);
            log.error("财务轨迹审计写入失败", ex);
            throw new BusinessException(AuditErrorCode.AUDIT_WRITE_BLOCKED, "审计写入失败，操作已阻断（强审计）", ex);
        }
    }
}
