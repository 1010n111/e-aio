package com.eaio.audit.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.audit.api.AuditAlertApi;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditErrorCode;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.dto.AuditAlertDTO;
import com.eaio.audit.api.dto.AuditAlertRuleDTO;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.audit.api.dto.AuditEventQuery;
import com.eaio.audit.config.AuditProperties;
import com.eaio.audit.infrastructure.persistence.entity.AlertEntity;
import com.eaio.audit.infrastructure.persistence.entity.AlertRuleEntity;
import com.eaio.audit.infrastructure.persistence.mapper.AuditAlertMapper;
import com.eaio.audit.infrastructure.persistence.mapper.AuditAlertRuleMapper;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditAlertService implements AuditAlertApi {
    private final AuditAlertRuleMapper ruleMapper;
    private final AuditAlertMapper alertMapper;
    private final AuditApi auditApi;
    private final IdGenerator idGenerator;
    private final TenantCtxProvider tenantCtxProvider;
    private final AuditProperties props;

    public AuditAlertService(AuditAlertRuleMapper ruleMapper, AuditAlertMapper alertMapper, AuditApi auditApi,
            IdGenerator idGenerator, TenantCtxProvider tenantCtxProvider, AuditProperties props) {
        this.ruleMapper = ruleMapper;
        this.alertMapper = alertMapper;
        this.auditApi = auditApi;
        this.idGenerator = idGenerator;
        this.tenantCtxProvider = tenantCtxProvider;
        this.props = props;
    }

    @Override
    public List<AuditAlertRuleDTO> listRules() {
        return ruleMapper.selectList(null).stream().map(AuditAlertService::toDTO).toList();
    }

    @Override
    @Transactional
    public Long saveRule(AuditAlertRuleDTO rule) {
        if (rule == null || rule.ruleName() == null || rule.ruleName().isBlank()) {
            throw new BusinessException(AuditErrorCode.AUDIT_WRITE_ARGUMENT_INVALID, "规则名称不能为空");
        }
        AlertRuleValidator.validate(rule.matchExpr());
        if (rule.level() < 1 || rule.level() > 3) {
            throw new BusinessException(AuditErrorCode.AUDIT_WRITE_ARGUMENT_INVALID, "告警级别必须为 1-3");
        }
        String channel = rule.notifyChannel() == null || rule.notifyChannel().isBlank()
                ? "SITE" : rule.notifyChannel().toUpperCase();
        if (!"SITE".equals(channel) && !"NONE".equals(channel)) {
            throw new BusinessException(AuditErrorCode.AUDIT_WRITE_ARGUMENT_INVALID, "通知渠道仅支持 SITE/NONE");
        }
        if (rule.windowSeconds() != null && rule.windowSeconds() < 10) {
            throw new BusinessException(AuditErrorCode.AUDIT_WRITE_ARGUMENT_INVALID, "窗口不能小于 10 秒");
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Long userId = currentUserId();
        AlertRuleEntity entity;
        if (rule.id() == null) {
            long activeRules = ruleMapper.selectCount(
                    new LambdaQueryWrapper<AlertRuleEntity>().eq(AlertRuleEntity::getDeleted, false));
            if (activeRules >= props.getAlert().getMaxRules()) {
                throw new BusinessException(AuditErrorCode.AUDIT_ALERT_RULE_INVALID,
                        "告警规则数量超出上限 " + props.getAlert().getMaxRules());
            }
            String code = rule.ruleCode() == null || rule.ruleCode().isBlank()
                    ? "CUSTOM_" + idGenerator.nextId() : rule.ruleCode().trim().toUpperCase();
            if (!code.matches("[A-Z][A-Z0-9_]{2,63}")) {
                throw new BusinessException(AuditErrorCode.AUDIT_WRITE_ARGUMENT_INVALID,
                        "规则编码仅允许大写字母、数字、下划线");
            }
            if (ruleMapper.selectCount(new LambdaQueryWrapper<AlertRuleEntity>()
                    .eq(AlertRuleEntity::getRuleCode, code)) > 0) {
                throw new BusinessException(AuditErrorCode.AUDIT_WRITE_ARGUMENT_INVALID, "规则编码已存在");
            }
            entity = new AlertRuleEntity();
            entity.setId(idGenerator.nextId());
            entity.setRuleCode(code);
            entity.setBuiltin(false);
            entity.setCreatedAt(now);
            entity.setCreatedBy(userId);
            entity.setVersion(1);
            entity.setDeleted(false);
        } else {
            entity = ruleMapper.selectById(rule.id());
            if (entity == null) {
                throw new BusinessException(AuditErrorCode.AUDIT_EVENT_NOT_FOUND, "告警规则不存在");
            }
            entity.setVersion(entity.getVersion() == null ? 1 : entity.getVersion() + 1);
        }
        entity.setRuleName(rule.ruleName().trim());
        entity.setEnabled(rule.enabled());
        entity.setLevel(rule.level());
        entity.setScope(rule.scope() == null || rule.scope().isBlank() ? "ALL" : rule.scope().trim());
        entity.setMatchExpr(rule.matchExpr().trim());
        entity.setWindowSeconds(rule.windowSeconds());
        entity.setThreshold(rule.threshold());
        entity.setNotifyChannel(channel);
        entity.setNotifyTarget(rule.notifyTarget());
        entity.setRemark(rule.remark());
        entity.setUpdatedAt(now);
        entity.setUpdatedBy(userId);
        if (entity.getId() == null || rule.id() == null) {
            ruleMapper.insert(entity);
        } else {
            ruleMapper.updateById(entity);
        }
        AuditEventCmd cmd = new AuditEventCmd(UUID.randomUUID(), null, now, userId, null,
                currentOrgId(), "audit", com.eaio.audit.api.AuditAction.CONFIG, "audit_alert_rule",
                String.valueOf(entity.getId()), "保存审计告警规则 " + entity.getRuleCode(), null,
                java.util.Map.of("id", entity.getId(), "ruleCode", entity.getRuleCode(),
                        "enabled", entity.getEnabled(), "matchExpr", entity.getMatchExpr()),
                AuditResult.SUCCESS, null, null, null, null, null, null,
                "alert-rule:" + entity.getRuleCode() + ":" + entity.getVersion(),
                com.eaio.audit.api.AuditSource.SYNC);
        auditApi.record(cmd);
        return entity.getId();
    }

    @Override
    public PageResult<AuditAlertDTO> listAlerts(AuditEventQuery query) {
        AuditEventQuery q = query == null ? new AuditEventQuery(null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, 1, 20, null, null) : query;
        Instant end = q.to() == null ? Instant.now() : q.to();
        Instant start = q.from() == null ? end.minus(30, ChronoUnit.DAYS) : q.from();
        if (!start.isBefore(end)) {
            throw new BusinessException(AuditErrorCode.AUDIT_QUERY_RANGE_TOO_LARGE, "开始时间必须早于结束时间");
        }
        int pageNum = Math.max(1, q.pageNum());
        int pageSize = q.pageSize() < 1 ? 20 : Math.min(q.pageSize(), 200);
        String ruleCode = q.keyword();
        String ackStatus = q.objectType();
        List<AlertEntity> rows = alertMapper.selectPage(start, end, ruleCode, ackStatus, pageSize,
                (pageNum - 1) * pageSize);
        long total = alertMapper.countPage(start, end, ruleCode, ackStatus);
        return PageResult.from(pageNum, pageSize, total, rows.stream().map(AuditAlertService::toDTO).toList());
    }

    @Override
    @Transactional
    public void ack(long alertId, String remark) {
        AlertEntity alert = alertMapper.findById(alertId);
        if (alert == null) {
            throw new BusinessException(AuditErrorCode.AUDIT_EVENT_NOT_FOUND, "告警不存在");
        }
        if (!"OPEN".equals(alert.getAckStatus())) {
            throw new BusinessException(AuditErrorCode.AUDIT_WRITE_ARGUMENT_INVALID, "仅待处理告警可确认");
        }
        Long userId = currentUserId();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        alertMapper.ack(alertId, userId);
        String note = remark == null ? "" : remark.trim();
        AuditEventCmd cmd = new AuditEventCmd(UUID.randomUUID(), null, now, userId, null,
                currentOrgId(), "audit", com.eaio.audit.api.AuditAction.CONFIG, "audit_alert",
                String.valueOf(alertId), "确认审计告警 " + alertId, null,
                java.util.Map.of("alertId", alertId, "ackStatus", "ACKED", "remark", note),
                AuditResult.SUCCESS, null, null, null, null, null, null,
                "alert-ack:" + alertId, com.eaio.audit.api.AuditSource.SYNC);
        auditApi.record(cmd);
    }

    private static AuditAlertRuleDTO toDTO(AlertRuleEntity e) {
        return new AuditAlertRuleDTO(e.getId(), e.getRuleCode(), e.getRuleName(),
                Boolean.TRUE.equals(e.getEnabled()), e.getLevel() == null ? 1 : e.getLevel(), e.getScope(),
                e.getMatchExpr(), e.getWindowSeconds(), e.getThreshold(), e.getNotifyChannel(),
                e.getNotifyTarget(), Boolean.TRUE.equals(e.getBuiltin()), e.getRemark());
    }

    private static AuditAlertDTO toDTO(AlertEntity e) {
        return new AuditAlertDTO(e.getId(), e.getRuleCode(), e.getLevel() == null ? 1 : e.getLevel(),
                e.getFingerprint(), e.getSubjectKey(), e.getChainKey(), e.getEventUid(), e.getWindowStart(),
                e.getHitValue(), e.getDetail(), e.getNotifyStatus(), e.getAckStatus(), e.getAckBy(),
                e.getAckAt(), e.getCreatedAt());
    }

    private Long currentUserId() {
        TenantContext ctx = tenantCtxProvider.current().orElse(null);
        return ctx == null ? 0L : ctx.userId();
    }

    private Long currentOrgId() {
        TenantContext ctx = tenantCtxProvider.current().orElse(null);
        return ctx == null ? null : ctx.orgId();
    }
}
