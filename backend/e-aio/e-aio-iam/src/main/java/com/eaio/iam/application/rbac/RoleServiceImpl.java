package com.eaio.iam.application.rbac;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.RoleApi;
import com.eaio.iam.application.event.OutboxWriter;
import com.eaio.iam.api.SoDCheckApi;
import com.eaio.iam.api.dto.PermissionChangeCmd;
import com.eaio.iam.api.dto.RoleAssignCmd;
import com.eaio.iam.api.dto.RoleDTO;
import com.eaio.iam.api.dto.RoleQuery;
import com.eaio.iam.api.dto.RoleSaveCmd;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.api.PermissionAuditEvent;
import com.eaio.iam.infrastructure.persistence.entity.Permission;
import com.eaio.iam.infrastructure.persistence.entity.Role;
import com.eaio.iam.infrastructure.persistence.entity.RolePermission;
import com.eaio.iam.infrastructure.persistence.entity.SysUser;
import com.eaio.iam.infrastructure.persistence.entity.UserRole;
import com.eaio.iam.infrastructure.persistence.mapper.PermissionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.RoleMapper;
import com.eaio.iam.infrastructure.persistence.mapper.RolePermissionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserRoleMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.MDC;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class RoleServiceImpl implements RoleApi {

    private final RoleMapper roleMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final PermissionMapper permissionMapper;
    private final UserRoleMapper userRoleMapper;
    private final SysUserMapper userMapper;
    private final PermissionServiceImpl permissionService;
    private final SoDCheckApi soDCheckApi;
    private final IdGenerator idGenerator;
    private final OutboxWriter outboxWriter;

    @Autowired(required = false)
    private ApplicationEventPublisher eventPublisher;

    public RoleServiceImpl(RoleMapper roleMapper, RolePermissionMapper rolePermissionMapper,
                           PermissionMapper permissionMapper, UserRoleMapper userRoleMapper,
                           SysUserMapper userMapper, PermissionServiceImpl permissionService,
                           SoDCheckApi soDCheckApi, IdGenerator idGenerator, OutboxWriter outboxWriter) {
        this.roleMapper = roleMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.permissionMapper = permissionMapper;
        this.userRoleMapper = userRoleMapper;
        this.userMapper = userMapper;
        this.permissionService = permissionService;
        this.soDCheckApi = soDCheckApi;
        this.idGenerator = idGenerator;
        this.outboxWriter = outboxWriter;
    }

    @Override
    public Optional<RoleDTO> get(long roleId) {
        Role role = roleMapper.selectById(roleId);
        if (role == null || Boolean.TRUE.equals(role.getDeleted())) {
            return Optional.empty();
        }
        return Optional.of(toDto(role));
    }

    @Override
    public PageResult<RoleDTO> getPage(RoleQuery query) {
        int pageNum = Math.max(1, query == null ? 1 : query.pageNum());
        int pageSize = Math.min(200, Math.max(1, query == null ? 20 : query.pageSize()));
        LambdaQueryWrapper<Role> wrapper = new LambdaQueryWrapper<Role>().eq(Role::getDeleted, false);
        if (query != null) {
            if (query.keyword() != null && !query.keyword().isBlank()) {
                wrapper.and(w -> w.like(Role::getCode, query.keyword()).or().like(Role::getName, query.keyword()));
            }
            if (query.roleType() != null && !query.roleType().isBlank()) {
                wrapper.eq(Role::getRoleType, query.roleType());
            }
            if (query.status() != null && !query.status().isBlank()) {
                wrapper.eq(Role::getStatus, query.status());
            }
        }
        wrapper.orderByAsc(Role::getSortOrder).orderByAsc(Role::getCode);
        Page<Role> page = roleMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<RoleDTO> records = page.getRecords().stream().map(this::toDto).toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    @Override
    @Transactional
    public long add(RoleSaveCmd cmd) {
        requireNonBlank(cmd.code(), IamErrorCode.ROLE_CODE_DUPLICATED);
        if (roleMapper.selectCount(new LambdaQueryWrapper<Role>().eq(Role::getCode, cmd.code())
                .eq(Role::getDeleted, false)) > 0) {
            throw new BusinessException(IamErrorCode.ROLE_CODE_DUPLICATED);
        }
        Role role = new Role();
        role.setId(idGenerator.nextId());
        apply(role, cmd);
        validateParent(role);
        Instant now = Instant.now();
        Long operator = currentUserId();
        role.setRoleType("CUSTOM");
        role.setSortOrder(0);
        role.setStatus("ENABLED");
        role.setCreatedAt(now);
        role.setCreatedBy(operator);
        role.setUpdatedAt(now);
        role.setUpdatedBy(operator);
        role.setVersion(0);
        role.setDeleted(false);
        roleMapper.insert(role);
        publishPermission(role.getId(), "ROLE_CREATE", List.of());
        return role.getId();
    }

    @Override
    @Transactional
    public void up(RoleSaveCmd cmd) {
        if (cmd.id() == null) {
            throw new BusinessException(IamErrorCode.ROLE_NOT_FOUND);
        }
        Role role = roleMapper.selectById(cmd.id());
        if (role == null || Boolean.TRUE.equals(role.getDeleted())) {
            throw new BusinessException(IamErrorCode.ROLE_NOT_FOUND);
        }
        if (!role.getCode().equals(cmd.code())
                && roleMapper.selectCount(new LambdaQueryWrapper<Role>().eq(Role::getCode, cmd.code())
                .ne(Role::getId, cmd.id()).eq(Role::getDeleted, false)) > 0) {
            throw new BusinessException(IamErrorCode.ROLE_CODE_DUPLICATED);
        }
        apply(role, cmd);
        validateParent(role);
        role.setUpdatedAt(Instant.now());
        role.setUpdatedBy(currentUserId());
        roleMapper.updateById(role);
        publishPermission(role.getId(), "ROLE_UPDATE", List.of());
    }

    @Override
    @Transactional
    public void del(long roleId) {
        Role role = roleMapper.selectById(roleId);
        if (role == null || Boolean.TRUE.equals(role.getDeleted())) {
            throw new BusinessException(IamErrorCode.ROLE_NOT_FOUND);
        }
        if (roleMapper.selectCount(new LambdaQueryWrapper<Role>().eq(Role::getParentId, roleId)
                .eq(Role::getDeleted, false)) > 0) {
            throw new BusinessException(IamErrorCode.ROLE_INHERITED);
        }
        if (userRoleMapper.selectCount(new LambdaQueryWrapper<UserRole>().eq(UserRole::getRoleId, roleId)
                .eq(UserRole::getStatus, "ACTIVE").eq(UserRole::getDeleted, false)) > 0) {
            throw new BusinessException(IamErrorCode.ROLE_IN_USE);
        }
        roleMapper.update(null, new LambdaUpdateWrapper<Role>().eq(Role::getId, roleId)
                .set(Role::getDeleted, true).set(Role::getUpdatedAt, Instant.now())
                .set(Role::getUpdatedBy, currentUserId()));
        publishPermission(roleId, "ROLE_DELETE", List.of());
    }

    @Override
    @Transactional
    public void assignPermissions(long roleId, List<Long> permissionIds) {
        Role role = roleMapper.selectById(roleId);
        if (role == null || Boolean.TRUE.equals(role.getDeleted())) {
            throw new BusinessException(IamErrorCode.ROLE_NOT_FOUND);
        }
        Set<Long> unique = new HashSet<>(permissionIds == null ? List.of() : permissionIds);
        if (!unique.isEmpty()) {
            long count = permissionMapper.selectCount(new LambdaQueryWrapper<Permission>()
                    .in(Permission::getId, unique).eq(Permission::getDeleted, false));
            if (count != unique.size()) {
                throw new BusinessException(IamErrorCode.PERMISSION_NOT_FOUND);
            }
        }
        rolePermissionMapper.delete(new LambdaQueryWrapper<RolePermission>().eq(RolePermission::getRoleId, roleId));
        Instant now = Instant.now();
        Long operator = currentUserId();
        for (Long permissionId : unique) {
            RolePermission entry = new RolePermission();
            entry.setId(idGenerator.nextId());
            entry.setRoleId(roleId);
            entry.setPermissionId(permissionId);
            entry.setEffect("GRANT");
            entry.setCreatedAt(now);
            entry.setCreatedBy(operator);
            entry.setUpdatedAt(now);
            entry.setUpdatedBy(operator);
            entry.setVersion(0);
            entry.setDeleted(false);
            rolePermissionMapper.insert(entry);
        }
        publishPermission(roleId, "ASSIGN", List.of());
    }

    @Override
    @Transactional
    public void assignUsers(RoleAssignCmd cmd) {
        Role role = roleMapper.selectById(cmd.roleId());
        if (role == null || Boolean.TRUE.equals(role.getDeleted())) {
            throw new BusinessException(IamErrorCode.ROLE_NOT_FOUND);
        }
        if (Boolean.TRUE.equals(role.getIsTemplate())) {
            throw new BusinessException(IamErrorCode.ROLE_TEMPLATE_NOT_ASSIGNABLE);
        }
        List<Long> userIds = cmd.userIds() == null ? List.of() : cmd.userIds();
        for (Long userId : userIds) {
            SysUser user = userMapper.selectById(userId);
            if (user == null || Boolean.TRUE.equals(user.getDeleted())) {
                throw new BusinessException(IamErrorCode.USER_NOT_FOUND);
            }
        }
        soDCheckApi.checkAssign(cmd);
        Instant now = Instant.now();
        Long operator = currentUserId();
        for (Long userId : userIds) {
            userRoleMapper.update(null, new LambdaUpdateWrapper<UserRole>()
                    .eq(UserRole::getUserId, userId).eq(UserRole::getRoleId, cmd.roleId())
                    .eq(UserRole::getStatus, "ACTIVE")
                    .set(UserRole::getStatus, "REVOKED")
                    .set(UserRole::getUpdatedAt, now).set(UserRole::getUpdatedBy, operator));
            UserRole link = new UserRole();
            link.setId(idGenerator.nextId());
            link.setUserId(userId);
            link.setRoleId(cmd.roleId());
            link.setOrgScopeId(cmd.orgScopeId());
            link.setStatus("ACTIVE");
            link.setStartAt(cmd.startAt());
            link.setEndAt(cmd.endAt());
            link.setGrantedBy(operator);
            link.setGrantedAt(now);
            link.setCreatedAt(now);
            link.setCreatedBy(operator);
            link.setUpdatedAt(now);
            link.setUpdatedBy(operator);
            link.setVersion(0);
            link.setDeleted(false);
            userRoleMapper.insert(link);
            publishUserRole(userId, "GRANT", List.of(cmd.roleId()));
        }
    }

    @Override
    public List<RoleDTO> inheritedRoles(long roleId) {
        Role role = roleMapper.selectById(roleId);
        if (role == null || Boolean.TRUE.equals(role.getDeleted())) {
            throw new BusinessException(IamErrorCode.ROLE_NOT_FOUND);
        }
        List<RoleDTO> result = new ArrayList<>();
        for (Role item : permissionService.roleChain(role)) {
            result.add(toDto(item));
        }
        return result;
    }

    private RoleDTO toDto(Role role) {
        List<Long> permissionIds = rolePermissionMapper.selectList(new LambdaQueryWrapper<RolePermission>()
                        .eq(RolePermission::getRoleId, role.getId()).eq(RolePermission::getDeleted, false)
                        .eq(RolePermission::getEffect, "GRANT")).stream()
                .map(RolePermission::getPermissionId).sorted().toList();
        return new RoleDTO(role.getId(), role.getCode(), role.getName(), role.getParentId(),
                role.getInheritMode(), Boolean.TRUE.equals(role.getIsTemplate()), role.getOrgScopeId(),
                role.getRoleType(), role.getStatus(), permissionIds);
    }

    private void publishPermission(long roleId, String changeType, List<Long> affectedUsers) {
        Long orgId = TenantContextHolder.get() == null ? null : TenantContextHolder.get().orgId();
        Long operator = TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
        String affected = affectedUsers.isEmpty() ? "null" : affectedUsers.toString();
        String eventId = java.util.UUID.randomUUID().toString();
        String payload = "{\"eventId\":" + OutboxWriter.quote(eventId)
                + ",\"subjectType\":\"ROLE\",\"subjectId\":" + roleId
                + ",\"changeType\":" + OutboxWriter.quote(changeType)
                + ",\"affectedUserIds\":" + affected
                + ",\"orgId\":" + (orgId == null ? "null" : orgId)
                + ",\"operatorId\":" + (operator == null ? "null" : operator)
                + ",\"occurredAt\":" + OutboxWriter.quote(Instant.now().toString()) + "}";
        outboxWriter.publish(eventId, "PermissionChangedEvent", "ROLE", String.valueOf(roleId), payload, orgId, operator);
        publishAudit(changeType, "ROLE", roleId);
    }

    private void publishUserRole(long userId, String changeType, List<Long> roleIds) {
        Long orgId = TenantContextHolder.get() == null ? null : TenantContextHolder.get().orgId();
        Long operator = TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
        String eventId = java.util.UUID.randomUUID().toString();
        String payload = "{\"eventId\":" + OutboxWriter.quote(eventId)
                + ",\"userId\":" + userId + ",\"changeType\":" + OutboxWriter.quote(changeType)
                + ",\"roleIds\":" + roleIds + ",\"orgId\":" + (orgId == null ? "null" : orgId)
                + ",\"operatorId\":" + (operator == null ? "null" : operator)
                + ",\"occurredAt\":" + OutboxWriter.quote(Instant.now().toString()) + "}";
        outboxWriter.publish(eventId, "UserRoleChangedEvent", "USER", String.valueOf(userId), payload, orgId, operator);
        publishAudit(changeType, "USER", userId);
    }

    private void publishAudit(String changeType, String subjectType, long subjectId) {
        if (eventPublisher == null) {
            return;
        }
        Long orgId = TenantContextHolder.get() == null ? null : TenantContextHolder.get().orgId();
        Long operator = TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
        eventPublisher.publishEvent(new PermissionAuditEvent(java.util.UUID.randomUUID().toString(),
                new PermissionChangeCmd(changeType, subjectType,
                subjectId, null, null, operator, orgId, null, null, MDC.get("traceId"), Instant.now())));
    }

    private void apply(Role role, RoleSaveCmd cmd) {
        role.setCode(cmd.code());
        role.setName(cmd.name());
        role.setParentId(cmd.parentId());
        role.setInheritMode(cmd.inheritMode() == null ? "INHERIT_AND_OVERRIDE" : cmd.inheritMode());
        role.setIsTemplate(Boolean.TRUE.equals(cmd.template()));
        role.setOrgScopeId(cmd.orgScopeId());
        role.setDescription(cmd.description());
        role.setStatus(role.getStatus() == null ? "ENABLED" : role.getStatus());
    }

    private void validateParent(Role role) {
        if (role.getParentId() == null) {
            return;
        }
        if (role.getParentId().equals(role.getId())) {
            throw new BusinessException(IamErrorCode.ROLE_INHERIT_INVALID);
        }
        Set<Long> seen = new HashSet<>();
        Long parentId = role.getParentId();
        int depth = 1;
        while (parentId != null) {
            if (parentId.equals(role.getId()) || !seen.add(parentId) || depth > 5) {
                throw new BusinessException(IamErrorCode.ROLE_INHERIT_INVALID);
            }
            Role parent = roleMapper.selectById(parentId);
            if (parent == null || Boolean.TRUE.equals(parent.getDeleted())) {
                throw new BusinessException(IamErrorCode.ROLE_INHERIT_INVALID);
            }
            parentId = parent.getParentId();
            depth++;
        }
    }

    private static void requireNonBlank(String value, IamErrorCode code) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(code);
        }
    }

    private static Long currentUserId() {
        return TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
    }
}
