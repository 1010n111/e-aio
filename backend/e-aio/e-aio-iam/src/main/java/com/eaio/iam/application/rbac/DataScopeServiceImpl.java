package com.eaio.iam.application.rbac;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.DataScopeApi;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.PermissionApi;
import com.eaio.iam.api.dto.DataScopeDTO;
import com.eaio.iam.api.dto.DataScopeRuleDTO;
import com.eaio.iam.api.dto.DataScopeRuleSaveCmd;
import com.eaio.iam.api.dto.DataScopeResourceDTO;
import com.eaio.iam.api.dto.DataScopeResourceSaveCmd;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.api.PermissionAuditEvent;
import com.eaio.iam.api.dto.PermissionChangeCmd;
import com.eaio.iam.infrastructure.persistence.entity.DataScopeResource;
import com.eaio.iam.infrastructure.persistence.entity.DataScopeRule;
import com.eaio.iam.infrastructure.persistence.mapper.DataScopeResourceMapper;
import com.eaio.iam.infrastructure.persistence.mapper.DataScopeRuleMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.MDC;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class DataScopeServiceImpl implements DataScopeApi {

    private static final Set<String> SCOPE_TYPES = Set.of("ALL", "ORG", "ORG_AND_SUB", "DEPT",
            "DEPT_AND_SUB", "CUSTOM", "SELF");
    private static final java.util.regex.Pattern IDENTIFIER =
            java.util.regex.Pattern.compile("^[a-z][a-z0-9_]{0,62}$");
    private final DataScopeRuleMapper ruleMapper;
    private final DataScopeResourceMapper resourceMapper;
    private final IdGenerator idGenerator;

    @Autowired(required = false)
    private PermissionApi permissionApi;

    @Autowired(required = false)
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    public DataScopeServiceImpl(DataScopeRuleMapper ruleMapper, DataScopeResourceMapper resourceMapper,
                                IdGenerator idGenerator) {
        this.ruleMapper = ruleMapper;
        this.resourceMapper = resourceMapper;
        this.idGenerator = idGenerator;
    }

    public DataScopeServiceImpl(DataScopeRuleMapper ruleMapper, IdGenerator idGenerator) {
        this(ruleMapper, null, idGenerator);
    }

    @Override
    public List<DataScopeRuleDTO> rules(Long roleId, Long userId) {
        LambdaQueryWrapper<DataScopeRule> wrapper = new LambdaQueryWrapper<DataScopeRule>()
                .eq(DataScopeRule::getDeleted, false);
        if (roleId != null && userId != null) {
            wrapper.and(w -> w.nested(r -> r.eq(DataScopeRule::getSubjectType, "ROLE")
                            .eq(DataScopeRule::getSubjectId, roleId))
                    .or().nested(u -> u.eq(DataScopeRule::getSubjectType, "USER")
                            .eq(DataScopeRule::getSubjectId, userId)));
        } else if (roleId != null) {
            wrapper.eq(DataScopeRule::getSubjectType, "ROLE").eq(DataScopeRule::getSubjectId, roleId);
        } else if (userId != null) {
            wrapper.eq(DataScopeRule::getSubjectType, "USER").eq(DataScopeRule::getSubjectId, userId);
        }
        wrapper.orderByDesc(DataScopeRule::getPriority).orderByAsc(DataScopeRule::getId);
        return ruleMapper.selectList(wrapper).stream().map(this::toDto).toList();
    }

    @Override
    @Transactional
    public long save(DataScopeRuleSaveCmd cmd) {
        if (cmd == null || cmd.subjectId() == null || cmd.resourceCode() == null
                || cmd.resourceCode().isBlank() || cmd.scopeType() == null) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID);
        }
        if (!SCOPE_TYPES.contains(cmd.scopeType())) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID);
        }
        String subjectType = cmd.subjectType() == null ? "ROLE" : cmd.subjectType().toUpperCase();
        if (!"ROLE".equals(subjectType) && !"USER".equals(subjectType)) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID);
        }
        String effect = cmd.effect() == null ? "ALLOW" : cmd.effect().toUpperCase();
        if (!"ALLOW".equals(effect) && !"DENY".equals(effect)) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID);
        }
        if (cmd.validFrom() != null && cmd.validTo() != null && cmd.validFrom().isAfter(cmd.validTo())) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID);
        }
        Instant now = Instant.now();
        Long operator = TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
        checkGrantNotAmplified(cmd, operator);
        DataScopeRule rule;
        if (cmd.id() != null) {
            rule = ruleMapper.selectById(cmd.id());
            if (rule == null || Boolean.TRUE.equals(rule.getDeleted())) {
                throw new BusinessException(IamErrorCode.DATA_SCOPE_RULE_NOT_FOUND);
            }
        } else {
            rule = new DataScopeRule();
            rule.setId(idGenerator.nextId());
            rule.setCreatedAt(now);
            rule.setCreatedBy(operator);
            rule.setVersion(0);
            rule.setDeleted(false);
        }
        rule.setSubjectType(subjectType);
        rule.setSubjectId(cmd.subjectId());
        rule.setResourceCode(cmd.resourceCode());
        rule.setScopeType(cmd.scopeType());
        rule.setCustomOrgIds(cmd.customOrgIds() == null || cmd.customOrgIds().isEmpty() ? null
                : cmd.customOrgIds().stream().map(String::valueOf).collect(Collectors.joining(",")));
        rule.setEffect(effect);
        rule.setPriority(cmd.priority() == null ? 0 : cmd.priority());
        rule.setValidFrom(cmd.validFrom());
        rule.setValidTo(cmd.validTo());
        rule.setUpdatedAt(now);
        rule.setUpdatedBy(operator);
        if (cmd.id() == null) {
            ruleMapper.insert(rule);
        } else {
            ruleMapper.updateById(rule);
        }
        publishAudit("SAVE", rule.getId());
        return rule.getId();
    }

    @Override
    @Transactional
    public void del(long ruleId) {
        DataScopeRule rule = ruleMapper.selectById(ruleId);
        if (rule == null || Boolean.TRUE.equals(rule.getDeleted())) {
            throw new BusinessException(IamErrorCode.DATA_SCOPE_RULE_NOT_FOUND);
        }
        Instant now = Instant.now();
        Long operator = TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
        ruleMapper.update(null, new LambdaUpdateWrapper<DataScopeRule>().eq(DataScopeRule::getId, ruleId)
                .set(DataScopeRule::getDeleted, true).set(DataScopeRule::getUpdatedAt, now)
                .set(DataScopeRule::getUpdatedBy, operator));
        publishAudit("DELETE", ruleId);
    }

    private DataScopeRuleDTO toDto(DataScopeRule r) {
        List<Long> orgIds = r.getCustomOrgIds() == null || r.getCustomOrgIds().isBlank() ? List.of()
                : Arrays.stream(r.getCustomOrgIds().split(",")).filter(s -> !s.isBlank())
                .map(Long::valueOf).toList();
        return new DataScopeRuleDTO(r.getId(), r.getSubjectType(), r.getSubjectId(), r.getResourceCode(),
                r.getScopeType(), orgIds, r.getEffect(), r.getPriority() == null ? 0 : r.getPriority(),
                r.getValidFrom(), r.getValidTo());
    }

    public List<DataScopeResourceDTO> resources() {
        List<DataScopeResource> rows = resourceMapper.selectList(new LambdaQueryWrapper<DataScopeResource>()
                .eq(DataScopeResource::getDeleted, false).orderByAsc(DataScopeResource::getResourceCode));
        return rows.stream().map(this::toResourceDto).toList();
    }

    @Transactional
    public long saveResource(DataScopeResourceSaveCmd cmd) {
        if (cmd == null || cmd.resourceCode() == null || cmd.resourceCode().isBlank()) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID);
        }
        validateIdentifier(cmd.orgColumn(), "org_column");
        validateIdentifier(cmd.ownerColumn(), "owner_column");
        validateIdentifier(cmd.deptColumn(), "dept_column");
        if (cmd.scopeTypes() != null) {
            for (String scope : cmd.scopeTypes()) {
                if (!SCOPE_TYPES.contains(scope)) {
                    throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "数据范围类型不合法");
                }
            }
        }
        Instant now = Instant.now();
        Long operator = TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
        boolean creating = cmd.id() == null;
        DataScopeResource row = creating ? null : resourceMapper.selectById(cmd.id());
        if (row == null) {
            if (!creating) {
                throw new BusinessException(IamErrorCode.DATA_SCOPE_RULE_NOT_FOUND);
            }
            row = new DataScopeResource();
            row.setId(idGenerator.nextId());
            row.setCreatedAt(now);
            row.setCreatedBy(operator);
            row.setVersion(0);
            row.setDeleted(false);
        }
        row.setResourceCode(cmd.resourceCode());
        row.setMaxScope(cmd.scopeTypes() == null ? null : String.join(",", cmd.scopeTypes()));
        row.setOrgColumn(cmd.orgColumn());
        row.setOwnerColumn(cmd.ownerColumn());
        row.setDeptColumn(cmd.deptColumn());
        row.setEnabled(cmd.enabled() == null || cmd.enabled());
        row.setDescription(cmd.resourceName());
        row.setUpdatedAt(now);
        row.setUpdatedBy(operator);
        if (creating) {
            resourceMapper.insert(row);
        } else {
            resourceMapper.updateById(row);
        }
        publishAudit("SAVE_RESOURCE", row.getId());
        return row.getId();
    }

    private void publishAudit(String changeType, long subjectId) {
        if (eventPublisher == null) {
            return;
        }
        Long orgId = TenantContextHolder.get() == null ? null : TenantContextHolder.get().orgId();
        Long operator = TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
        eventPublisher.publishEvent(new PermissionAuditEvent(java.util.UUID.randomUUID().toString(),
                new PermissionChangeCmd(changeType, "DATA_SCOPE",
                subjectId, null, null, operator, orgId, null, null, MDC.get("traceId"), Instant.now())));
    }

    private DataScopeResourceDTO toResourceDto(DataScopeResource r) {
        List<String> scopes = r.getMaxScope() == null || r.getMaxScope().isBlank() ? List.of()
                : Arrays.stream(r.getMaxScope().split(",")).map(String::trim).filter(s -> !s.isBlank()).toList();
        return new DataScopeResourceDTO(r.getId(), r.getResourceCode(), r.getDescription(), scopes,
                r.getOrgColumn(), r.getOwnerColumn(), r.getDeptColumn(),
                r.getEnabled() == null || r.getEnabled());
    }

    private void checkGrantNotAmplified(DataScopeRuleSaveCmd cmd, Long operator) {
        if (permissionApi == null || operator == null || !"ALLOW".equalsIgnoreCase(cmd.effect())) {
            return;
        }
        Long orgId = TenantContextHolder.get() == null ? null : TenantContextHolder.get().orgId();
        if (orgId == null) {
            return;
        }
        DataScopeDTO actor = permissionApi.resolveDataScope(operator, cmd.resourceCode(), orgId);
        if ("ALL".equals(actor.scopeType()) || "EMPTY_NO_RULE".equals(actor.scopeType())) {
            return;
        }
        String requested = cmd.scopeType();
        if ("ALL".equals(requested) || "SELF".equals(actor.scopeType())) {
            throw new BusinessException(IamErrorCode.DATA_SCOPE_DENIED);
        }
        if ("CUSTOM".equals(requested)) {
            if (cmd.customOrgIds() != null && !cmd.customOrgIds().isEmpty()
                    && !"CUSTOM".equals(actor.scopeType())) {
                throw new BusinessException(IamErrorCode.DATA_SCOPE_DENIED);
            }
            if (cmd.customOrgIds() != null && !cmd.customOrgIds().isEmpty()
                    && !actor.orgIds().containsAll(cmd.customOrgIds())) {
                throw new BusinessException(IamErrorCode.DATA_SCOPE_DENIED);
            }
            return;
        }
        if (requested.endsWith("_AND_SUB") && !actor.scopeType().endsWith("_AND_SUB")
                && !"CUSTOM".equals(actor.scopeType())) {
            throw new BusinessException(IamErrorCode.DATA_SCOPE_DENIED);
        }
        if ("ORG".equals(requested) || "DEPT".equals(requested)) {
            if (!"CUSTOM".equals(actor.scopeType()) && !actor.orgIds().contains(orgId)) {
                throw new BusinessException(IamErrorCode.DATA_SCOPE_DENIED);
            }
        }
        if ("CUSTOM".equals(actor.scopeType()) && !"CUSTOM".equals(requested)) {
            if ("ORG".equals(requested) || "DEPT".equals(requested)) {
                if (!actor.orgIds().contains(orgId)) {
                    throw new BusinessException(IamErrorCode.DATA_SCOPE_DENIED);
                }
            } else {
                throw new BusinessException(IamErrorCode.DATA_SCOPE_DENIED);
            }
        }
    }

    private static void validateIdentifier(String value, String field) {
        if (value != null && !value.isBlank() && !IDENTIFIER.matcher(value).matches()) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, field + " 不合法");
        }
    }
}
