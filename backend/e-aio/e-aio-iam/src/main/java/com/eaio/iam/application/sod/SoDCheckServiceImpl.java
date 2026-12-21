package com.eaio.iam.application.sod;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.SoDCheckApi;
import com.eaio.iam.api.dto.RoleAssignCmd;
import com.eaio.iam.api.dto.SoDCheckResultDTO;
import com.eaio.iam.api.dto.SoDConflictDTO;
import com.eaio.iam.api.dto.SoDExemptCmd;
import com.eaio.iam.api.dto.SoDExemptDTO;
import com.eaio.iam.api.dto.SoDRuleDTO;
import com.eaio.iam.api.dto.SoDRuleSaveCmd;
import com.eaio.iam.api.dto.SodPermissionGroupDTO;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.application.rbac.PermissionServiceImpl;
import com.eaio.iam.infrastructure.persistence.entity.Permission;
import com.eaio.iam.infrastructure.persistence.entity.Role;
import com.eaio.iam.infrastructure.persistence.entity.RolePermission;
import com.eaio.iam.infrastructure.persistence.entity.SodExemption;
import com.eaio.iam.infrastructure.persistence.entity.SodRule;
import com.eaio.iam.infrastructure.persistence.entity.SodRulePermission;
import com.eaio.iam.infrastructure.persistence.mapper.PermissionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.RoleMapper;
import com.eaio.iam.infrastructure.persistence.mapper.RolePermissionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SodExemptionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SodRuleMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SodRulePermissionMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class SoDCheckServiceImpl implements SoDCheckApi {

    private final SodRuleMapper ruleMapper;
    private final SodRulePermissionMapper rulePermissionMapper;
    private final SodExemptionMapper exemptionMapper;
    private final PermissionServiceImpl permissionService;
    private final PermissionMapper permissionMapper;
    private final RoleMapper roleMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final IdGenerator idGenerator;

    @Autowired
    public SoDCheckServiceImpl(SodRuleMapper ruleMapper, SodRulePermissionMapper rulePermissionMapper,
                               SodExemptionMapper exemptionMapper, PermissionServiceImpl permissionService,
                               PermissionMapper permissionMapper, RoleMapper roleMapper,
                               RolePermissionMapper rolePermissionMapper, IdGenerator idGenerator) {
        this.ruleMapper = ruleMapper;
        this.rulePermissionMapper = rulePermissionMapper;
        this.exemptionMapper = exemptionMapper;
        this.permissionService = permissionService;
        this.permissionMapper = permissionMapper;
        this.roleMapper = roleMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.idGenerator = idGenerator;
    }

    public SoDCheckServiceImpl(SodRuleMapper ruleMapper, SodRulePermissionMapper rulePermissionMapper,
                               SodExemptionMapper exemptionMapper, PermissionServiceImpl permissionService,
                               PermissionMapper permissionMapper, RoleMapper roleMapper,
                               RolePermissionMapper rolePermissionMapper) {
        this(ruleMapper, rulePermissionMapper, exemptionMapper, permissionService, permissionMapper,
                roleMapper, rolePermissionMapper, null);
    }

    @Override
    public SoDCheckResultDTO check(long userId, Collection<String> permissionCodes) {
        Set<String> codes = new HashSet<>(permissionService.listPermissions(userId));
        if (permissionCodes != null) {
            codes.addAll(permissionCodes);
        }
        List<SodRule> rules = ruleMapper.selectList(new LambdaQueryWrapper<SodRule>()
                .eq(SodRule::getDeleted, false).eq(SodRule::getStatus, "ACTIVE"));
        Instant now = Instant.now();
        Long currentOrgId = TenantContextHolder.get() == null ? null : TenantContextHolder.get().orgId();
        List<SoDConflictDTO> conflicts = new ArrayList<>();
        for (SodRule rule : rules) {
            if ("ORG".equalsIgnoreCase(rule.getScopeType())
                    && (rule.getOrgId() == null || !rule.getOrgId().equals(currentOrgId))) {
                continue;
            }
            if (!Boolean.TRUE.equals(rule.getEnforce()) || exempt(rule.getId(), userId, now)) {
                continue;
            }
            Map<Integer, Set<String>> matched = matchedGroups(rule.getId(), codes);
            mergeConflicts(rule, matched, conflicts);
        }
        return new SoDCheckResultDTO(conflicts.isEmpty(), conflicts);
    }

    @Override
    public SoDCheckResultDTO checkAssign(RoleAssignCmd cmd) {
        Role role = roleMapper.selectById(cmd.roleId());
        if (role == null || Boolean.TRUE.equals(role.getDeleted())) {
            throw new BusinessException(IamErrorCode.ROLE_NOT_FOUND);
        }
        if (Boolean.TRUE.equals(role.getIsTemplate())) {
            throw new BusinessException(IamErrorCode.ROLE_TEMPLATE_NOT_ASSIGNABLE);
        }
        Set<String> roleCodes = new HashSet<>();
        List<RolePermission> entries = rolePermissionMapper.selectList(new LambdaQueryWrapper<RolePermission>()
                .eq(RolePermission::getRoleId, role.getId()).eq(RolePermission::getEffect, "GRANT")
                .eq(RolePermission::getDeleted, false));
        if (!entries.isEmpty()) {
            List<Long> permissionIds = entries.stream().map(RolePermission::getPermissionId).toList();
            for (Permission permission : permissionMapper.selectList(new LambdaQueryWrapper<Permission>()
                    .in(Permission::getId, permissionIds).eq(Permission::getDeleted, false))) {
                roleCodes.add(permission.getCode());
            }
        }
        if (cmd.userIds() != null) {
            for (Long userId : cmd.userIds()) {
                SoDCheckResultDTO result = check(userId, roleCodes);
                if (!result.passed()) {
                    SoDConflictDTO conflict = result.conflicts().get(0);
                    throw new BusinessException(IamErrorCode.SOD_CONFLICT,
                            "违反职责分离约束：" + conflict.ruleName() + "（" + conflict.ruleCode()
                                    + "）：" + conflict.permissionA() + " 与 " + conflict.permissionB() + " 互斥");
                }
            }
        }
        return new SoDCheckResultDTO(true, List.of());
    }

    @Override
    public List<SoDRuleDTO> listRules() {
        List<SodRule> rules = ruleMapper.selectList(new LambdaQueryWrapper<SodRule>()
                .eq(SodRule::getDeleted, false).orderByAsc(SodRule::getCode));
        List<SoDRuleDTO> result = new ArrayList<>();
        for (SodRule rule : rules) {
            List<SodRulePermission> rows = rulePermissionMapper.selectList(new LambdaQueryWrapper<SodRulePermission>()
                    .eq(SodRulePermission::getRuleId, rule.getId()).eq(SodRulePermission::getDeleted, false)
                    .orderByAsc(SodRulePermission::getMutualGroup));
            Map<Integer, List<String>> grouped = new LinkedHashMap<>();
            for (SodRulePermission row : rows) {
                grouped.computeIfAbsent(row.getMutualGroup() == null ? 1 : row.getMutualGroup(),
                        key -> new ArrayList<>()).add(row.getPermissionCode());
            }
            List<SodPermissionGroupDTO> groups = grouped.entrySet().stream()
                    .map(e -> new SodPermissionGroupDTO(e.getKey(), e.getValue())).toList();
            result.add(new SoDRuleDTO(rule.getId(), rule.getCode(), rule.getName(), rule.getSeverity(),
                    rule.getScopeType(), rule.getOrgId(), Boolean.TRUE.equals(rule.getEnforce()),
                    rule.getStatus(), groups));
        }
        return result;
    }

    private Map<Integer, Set<String>> matchedGroups(Long ruleId, Set<String> codes) {
        Map<Integer, Set<String>> matched = new LinkedHashMap<>();
        for (SodRulePermission row : rulePermissionMapper.selectList(new LambdaQueryWrapper<SodRulePermission>()
                .eq(SodRulePermission::getRuleId, ruleId).eq(SodRulePermission::getDeleted, false))) {
            if (!codes.contains(row.getPermissionCode())) {
                continue;
            }
            int group = row.getMutualGroup() == null ? 1 : row.getMutualGroup();
            matched.computeIfAbsent(group, key -> new LinkedHashSet<>()).add(row.getPermissionCode());
        }
        return matched;
    }

    private void mergeConflicts(SodRule rule, Map<Integer, Set<String>> matched, List<SoDConflictDTO> conflicts) {
        if (matched.size() < 2) {
            return;
        }
        List<Set<String>> groups = new ArrayList<>(matched.values());
        for (int i = 0; i < groups.size() - 1; i++) {
            for (int j = i + 1; j < groups.size(); j++) {
                conflicts.add(new SoDConflictDTO(rule.getCode(), rule.getName(),
                        groups.get(i).iterator().next(), groups.get(j).iterator().next(), rule.getSeverity()));
            }
        }
    }

    private boolean exempt(Long ruleId, long userId, Instant now) {
        return exemptionMapper.selectCount(new LambdaQueryWrapper<SodExemption>()
                .eq(SodExemption::getRuleId, ruleId).eq(SodExemption::getUserId, userId)
                .eq(SodExemption::getStatus, "ACTIVE").eq(SodExemption::getDeleted, false)
                .and(w -> w.isNull(SodExemption::getValidFrom).or().le(SodExemption::getValidFrom, now))
                .and(w -> w.isNull(SodExemption::getValidTo).or().gt(SodExemption::getValidTo, now))) > 0;
    }

    @Transactional
    public long saveRule(SoDRuleSaveCmd cmd) {
        if (cmd == null || cmd.code() == null || cmd.code().isBlank()
                || cmd.name() == null || cmd.name().isBlank()) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID);
        }
        Long operator = TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
        Instant now = Instant.now();
        SodRule rule = cmd.id() == null ? null : ruleMapper.selectById(cmd.id());
        if (rule == null || Boolean.TRUE.equals(rule.getDeleted())) {
            if (cmd.id() != null) {
                throw new BusinessException(IamErrorCode.SOD_RULE_NOT_FOUND);
            }
            long dup = ruleMapper.selectCount(new LambdaQueryWrapper<SodRule>()
                    .eq(SodRule::getCode, cmd.code()).eq(SodRule::getDeleted, false));
            if (dup > 0) {
                throw new BusinessException(IamErrorCode.SOD_RULE_DUPLICATED);
            }
            rule = new SodRule();
            rule.setId(idGenerator.nextId());
            rule.setCode(cmd.code());
            rule.setCreatedAt(now);
            rule.setCreatedBy(operator);
            rule.setVersion(0);
            rule.setDeleted(false);
        }
        if (cmd.groups() == null || cmd.groups().size() < 2
                || cmd.groups().stream().anyMatch(g -> g == null || g.permissionCodes() == null
                || g.permissionCodes().isEmpty() || g.permissionCodes().stream().anyMatch(c -> c == null || c.isBlank()))) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID);
        }
        rule.setName(cmd.name());
        rule.setSeverity(cmd.severity());
        rule.setScopeType(cmd.scopeType());
        rule.setOrgId(cmd.orgId());
        rule.setEnforce(cmd.enforce() == null || cmd.enforce());
        rule.setStatus(cmd.status() == null || cmd.status().isBlank() ? "ACTIVE" : cmd.status());
        rule.setDescription(cmd.description());
        rule.setUpdatedAt(now);
        rule.setUpdatedBy(operator);
        if (cmd.id() == null) {
            ruleMapper.insert(rule);
        } else {
            ruleMapper.updateById(rule);
            rulePermissionMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<SodRulePermission>()
                    .eq(SodRulePermission::getRuleId, rule.getId()).eq(SodRulePermission::getDeleted, false)
                    .set(SodRulePermission::getDeleted, true).set(SodRulePermission::getUpdatedAt, now)
                    .set(SodRulePermission::getUpdatedBy, operator));
        }
        for (SodPermissionGroupDTO group : cmd.groups()) {
            for (String code : new LinkedHashSet<>(group.permissionCodes())) {
                SodRulePermission permission = new SodRulePermission();
                permission.setId(idGenerator.nextId());
                permission.setRuleId(rule.getId());
                permission.setPermissionCode(code);
                permission.setMutualGroup(group.mutualGroup());
                permission.setCreatedAt(now);
                permission.setCreatedBy(operator);
                permission.setUpdatedAt(now);
                permission.setUpdatedBy(operator);
                permission.setVersion(0);
                permission.setDeleted(false);
                rulePermissionMapper.insert(permission);
            }
        }
        return rule.getId();
    }

    @Transactional
    public void deleteRule(long ruleId) {
        SodRule rule = ruleMapper.selectById(ruleId);
        if (rule == null || Boolean.TRUE.equals(rule.getDeleted())) {
            throw new BusinessException(IamErrorCode.SOD_RULE_NOT_FOUND);
        }
        Long operator = TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
        Instant now = Instant.now();
        ruleMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<SodRule>()
                .eq(SodRule::getId, ruleId).set(SodRule::getDeleted, true)
                .set(SodRule::getUpdatedAt, now).set(SodRule::getUpdatedBy, operator));
        rulePermissionMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<SodRulePermission>()
                .eq(SodRulePermission::getRuleId, ruleId).eq(SodRulePermission::getDeleted, false)
                .set(SodRulePermission::getDeleted, true).set(SodRulePermission::getUpdatedAt, now)
                .set(SodRulePermission::getUpdatedBy, operator));
    }

    @Transactional
    public SoDExemptDTO saveExemption(SoDExemptCmd cmd) {
        if (cmd == null || cmd.ruleId() == null || cmd.userId() == null) {
            throw new BusinessException(IamErrorCode.SOD_EXEMPTION_INVALID);
        }
        SodRule rule = ruleMapper.selectById(cmd.ruleId());
        if (rule == null || Boolean.TRUE.equals(rule.getDeleted())) {
            throw new BusinessException(IamErrorCode.SOD_RULE_NOT_FOUND);
        }
        if (cmd.validFrom() != null && cmd.validTo() != null && !cmd.validTo().isAfter(cmd.validFrom())) {
            throw new BusinessException(IamErrorCode.SOD_EXEMPTION_INVALID);
        }
        Long operator = TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
        Instant now = Instant.now();
        SodExemption row = cmd.id() == null ? null : exemptionMapper.selectById(cmd.id());
        boolean creating = row == null;
        if (creating) {
            row = new SodExemption();
            row.setId(idGenerator.nextId());
            row.setCreatedAt(now);
            row.setCreatedBy(operator);
            row.setVersion(0);
            row.setDeleted(false);
        }
        row.setRuleId(cmd.ruleId());
        row.setUserId(cmd.userId());
        row.setReason(cmd.reason());
        row.setApprovedBy(cmd.approvedBy() == null ? operator : cmd.approvedBy());
        row.setValidFrom(cmd.validFrom());
        row.setValidTo(cmd.validTo());
        row.setStatus(cmd.status() == null || cmd.status().isBlank() ? "ACTIVE" : cmd.status());
        row.setUpdatedAt(now);
        row.setUpdatedBy(operator);
        if (creating) {
            exemptionMapper.insert(row);
        } else {
            exemptionMapper.updateById(row);
        }
        return new SoDExemptDTO(row.getId(), row.getRuleId(), row.getUserId(), row.getReason(),
                row.getApprovedBy(), row.getValidFrom(), row.getValidTo(), row.getStatus());
    }
}
