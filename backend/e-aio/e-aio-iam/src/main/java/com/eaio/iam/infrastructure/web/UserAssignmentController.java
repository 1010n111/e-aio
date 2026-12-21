package com.eaio.iam.infrastructure.web;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.SoDCheckApi;
import com.eaio.iam.api.dto.SoDCheckResultDTO;
import com.eaio.iam.api.dto.UserOrgAssignCmd;
import com.eaio.iam.api.dto.UserOrgUnassignCmd;
import com.eaio.iam.api.dto.UserRoleAssignCmd;
import com.eaio.iam.api.dto.UserRoleRevokeCmd;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.infrastructure.persistence.entity.OrgNode;
import com.eaio.iam.infrastructure.persistence.entity.Permission;
import com.eaio.iam.infrastructure.persistence.entity.Position;
import com.eaio.iam.infrastructure.persistence.entity.Role;
import com.eaio.iam.infrastructure.persistence.entity.RolePermission;
import com.eaio.iam.infrastructure.persistence.entity.SysUser;
import com.eaio.iam.infrastructure.persistence.entity.UserOrg;
import com.eaio.iam.infrastructure.persistence.entity.UserRole;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.PermissionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.PositionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.RoleMapper;
import com.eaio.iam.infrastructure.persistence.mapper.RolePermissionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserOrgMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserRoleMapper;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/iam/user")
@ConditionalOnProperty(name = "spring.datasource.url")
public class UserAssignmentController {

    private final UserRoleMapper userRoleMapper;
    private final UserOrgMapper userOrgMapper;
    private final RoleMapper roleMapper;
    private final SysUserMapper userMapper;
    private final OrgNodeMapper orgNodeMapper;
    private final PositionMapper positionMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final PermissionMapper permissionMapper;
    private final SoDCheckApi soDCheckApi;
    private final IdGenerator idGenerator;

    public UserAssignmentController(UserRoleMapper userRoleMapper, UserOrgMapper userOrgMapper,
                                    RoleMapper roleMapper, SysUserMapper userMapper,
                                    OrgNodeMapper orgNodeMapper, PositionMapper positionMapper,
                                    RolePermissionMapper rolePermissionMapper, PermissionMapper permissionMapper,
                                    SoDCheckApi soDCheckApi, IdGenerator idGenerator) {
        this.userRoleMapper = userRoleMapper;
        this.userOrgMapper = userOrgMapper;
        this.roleMapper = roleMapper;
        this.userMapper = userMapper;
        this.orgNodeMapper = orgNodeMapper;
        this.positionMapper = positionMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.permissionMapper = permissionMapper;
        this.soDCheckApi = soDCheckApi;
        this.idGenerator = idGenerator;
    }

    @PostMapping("/AssignRoles")
    @PreAuthorize("hasAuthority('iam:user:role')")
    @Transactional
    public void assignRoles(@Valid @RequestBody UserRoleAssignCmd cmd) {
        requireUser(cmd.userId());
        if (cmd.roleIds() == null || cmd.roleIds().isEmpty()) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "角色列表不能为空");
        }
        if (cmd.startAt() != null && cmd.endAt() != null && !cmd.endAt().isAfter(cmd.startAt())) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "授权有效期不合法");
        }
        Set<Long> roleIds = new LinkedHashSet<>();
        Set<String> permissionCodes = new LinkedHashSet<>();
        for (Long roleId : cmd.roleIds()) {
            if (roleId == null) {
                throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "角色标识不能为空");
            }
            Role role = roleMapper.selectById(roleId);
            if (role == null || Boolean.TRUE.equals(role.getDeleted())) {
                throw new BusinessException(IamErrorCode.ROLE_NOT_FOUND);
            }
            if (Boolean.TRUE.equals(role.getIsTemplate())) {
                throw new BusinessException(IamErrorCode.ROLE_TEMPLATE_NOT_ASSIGNABLE);
            }
            roleIds.add(roleId);
            collectPermissionCodes(roleId, permissionCodes);
        }
        SoDCheckResultDTO result = soDCheckApi.check(cmd.userId(), permissionCodes);
        if (!result.passed()) {
            throw new BusinessException(IamErrorCode.SOD_CONFLICT);
        }
        Instant now = Instant.now();
        Long operator = currentUserId();
        for (Long roleId : roleIds) {
            LambdaUpdateWrapper<UserRole> revoke = new LambdaUpdateWrapper<UserRole>()
                    .eq(UserRole::getUserId, cmd.userId())
                    .eq(UserRole::getRoleId, roleId)
                    .eq(UserRole::getStatus, "ACTIVE")
                    .eq(UserRole::getDeleted, false)
                    .set(UserRole::getStatus, "REVOKED")
                    .set(UserRole::getUpdatedAt, now)
                    .set(UserRole::getUpdatedBy, operator);
            if (cmd.orgScopeId() == null) {
                revoke.isNull(UserRole::getOrgScopeId);
            } else {
                revoke.eq(UserRole::getOrgScopeId, cmd.orgScopeId());
            }
            userRoleMapper.update(null, revoke);
            UserRole link = new UserRole();
            link.setId(idGenerator.nextId());
            link.setUserId(cmd.userId());
            link.setRoleId(roleId);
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
        }
    }

    @PostMapping("/RevokeRoles")
    @PreAuthorize("hasAuthority('iam:user:role')")
    @Transactional
    public void revokeRoles(@Valid @RequestBody UserRoleRevokeCmd cmd) {
        requireUser(cmd.userId());
        if (cmd.roleIds() == null || cmd.roleIds().isEmpty()) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "角色列表不能为空");
        }
        LambdaUpdateWrapper<UserRole> update = new LambdaUpdateWrapper<UserRole>()
                .eq(UserRole::getUserId, cmd.userId())
                .in(UserRole::getRoleId, cmd.roleIds())
                .eq(UserRole::getStatus, "ACTIVE")
                .eq(UserRole::getDeleted, false)
                .set(UserRole::getStatus, "REVOKED")
                .set(UserRole::getUpdatedAt, Instant.now())
                .set(UserRole::getUpdatedBy, currentUserId());
        if (cmd.orgScopeId() != null) {
            update.eq(UserRole::getOrgScopeId, cmd.orgScopeId());
        }
        userRoleMapper.update(null, update);
    }

    @PostMapping("/AssignOrg")
    @PreAuthorize("hasAuthority('iam:user:up')")
    @Transactional
    public long assignOrg(@Valid @RequestBody UserOrgAssignCmd cmd) {
        requireUser(cmd.userId());
        OrgNode org = orgNodeMapper.selectById(cmd.orgId());
        if (org == null || Boolean.TRUE.equals(org.getDeleted())) {
            throw new BusinessException(IamErrorCode.ORG_NOT_FOUND);
        }
        if (cmd.positionId() != null) {
            Position position = positionMapper.selectById(cmd.positionId());
            if (position == null || Boolean.TRUE.equals(position.getDeleted())) {
                throw new BusinessException(IamErrorCode.ORG_NOT_FOUND, "岗位不存在");
            }
        }
        Instant now = Instant.now();
        Long operator = currentUserId();
        UserOrg existing = userOrgMapper.selectOne(new LambdaQueryWrapper<UserOrg>()
                .eq(UserOrg::getUserId, cmd.userId())
                .eq(UserOrg::getOrgId, cmd.orgId())
                .eq(UserOrg::getDeleted, false).last("LIMIT 1"));
        long otherActive = userOrgMapper.selectCount(new LambdaQueryWrapper<UserOrg>()
                .eq(UserOrg::getUserId, cmd.userId())
                .eq(UserOrg::getDeleted, false)
                .ne(UserOrg::getOrgId, cmd.orgId()));
        boolean primary;
        if (cmd.primaryOrg() != null) {
            primary = cmd.primaryOrg();
        } else if (existing != null) {
            primary = Boolean.TRUE.equals(existing.getIsPrimary());
        } else {
            primary = otherActive == 0;
        }
        if (primary) {
            userOrgMapper.update(null, new LambdaUpdateWrapper<UserOrg>()
                    .eq(UserOrg::getUserId, cmd.userId())
                    .eq(UserOrg::getDeleted, false)
                    .eq(UserOrg::getIsPrimary, true)
                    .set(UserOrg::getIsPrimary, false)
                    .set(UserOrg::getUpdatedAt, now)
                    .set(UserOrg::getUpdatedBy, operator));
        }
        if (existing != null) {
            userOrgMapper.update(null, new LambdaUpdateWrapper<UserOrg>()
                    .eq(UserOrg::getId, existing.getId())
                    .set(UserOrg::getPositionId, cmd.positionId())
                    .set(UserOrg::getIsPrimary, primary)
                    .set(UserOrg::getStatus, "ACTIVE")
                    .set(UserOrg::getUpdatedAt, now)
                    .set(UserOrg::getUpdatedBy, operator));
            return existing.getId();
        }
        UserOrg row = new UserOrg();
        row.setId(idGenerator.nextId());
        row.setUserId(cmd.userId());
        row.setOrgId(cmd.orgId());
        row.setPositionId(cmd.positionId());
        row.setIsPrimary(primary);
        row.setStatus("ACTIVE");
        row.setCreatedAt(now);
        row.setCreatedBy(operator);
        row.setUpdatedAt(now);
        row.setUpdatedBy(operator);
        row.setVersion(0);
        row.setDeleted(false);
        userOrgMapper.insert(row);
        return row.getId();
    }

    @PostMapping("/UnassignOrg")
    @PreAuthorize("hasAuthority('iam:user:up')")
    @Transactional
    public void unassignOrg(@Valid @RequestBody UserOrgUnassignCmd cmd) {
        requireUser(cmd.userId());
        userOrgMapper.update(null, new LambdaUpdateWrapper<UserOrg>()
                .eq(UserOrg::getUserId, cmd.userId())
                .eq(UserOrg::getOrgId, cmd.orgId())
                .eq(UserOrg::getDeleted, false)
                .set(UserOrg::getDeleted, true)
                .set(UserOrg::getUpdatedAt, Instant.now())
                .set(UserOrg::getUpdatedBy, currentUserId()));
    }

    private void collectPermissionCodes(Long roleId, Set<String> codes) {
        List<RolePermission> entries = rolePermissionMapper.selectList(new LambdaQueryWrapper<RolePermission>()
                .eq(RolePermission::getRoleId, roleId)
                .eq(RolePermission::getEffect, "GRANT")
                .eq(RolePermission::getDeleted, false));
        if (entries.isEmpty()) {
            return;
        }
        List<Long> permissionIds = entries.stream().map(RolePermission::getPermissionId).toList();
        for (Permission permission : permissionMapper.selectList(new LambdaQueryWrapper<Permission>()
                .in(Permission::getId, permissionIds).eq(Permission::getDeleted, false))) {
            codes.add(permission.getCode());
        }
    }

    private SysUser requireUser(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || Boolean.TRUE.equals(user.getDeleted())) {
            throw new BusinessException(IamErrorCode.USER_NOT_FOUND);
        }
        return user;
    }

    private static Long currentUserId() {
        return TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
    }
}
