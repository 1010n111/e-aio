package com.eaio.iam.application.rbac;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.PermissionApi;
import com.eaio.iam.api.dto.DataScopeDTO;
import com.eaio.iam.api.dto.FieldPermissionDTO;
import com.eaio.iam.api.dto.MenuNodeDTO;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.infrastructure.persistence.entity.AccessGrant;
import com.eaio.iam.infrastructure.persistence.entity.DataScopeResource;
import com.eaio.iam.infrastructure.persistence.entity.DataScopeRule;
import com.eaio.iam.infrastructure.persistence.entity.FieldPermission;
import com.eaio.iam.infrastructure.persistence.entity.OrgNode;
import com.eaio.iam.infrastructure.persistence.entity.Permission;
import com.eaio.iam.infrastructure.persistence.entity.Role;
import com.eaio.iam.infrastructure.persistence.entity.RolePermission;
import com.eaio.iam.infrastructure.persistence.entity.SysUser;
import com.eaio.iam.infrastructure.persistence.entity.UserRole;
import com.eaio.iam.infrastructure.persistence.mapper.AccessGrantMapper;
import com.eaio.iam.infrastructure.persistence.mapper.DataScopeResourceMapper;
import com.eaio.iam.infrastructure.persistence.mapper.DataScopeRuleMapper;
import com.eaio.iam.infrastructure.persistence.mapper.FieldPermissionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.PermissionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.RoleMapper;
import com.eaio.iam.infrastructure.persistence.mapper.RolePermissionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserRoleMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class PermissionServiceImpl implements PermissionApi {

    private static final Pattern ORG_PATH = Pattern.compile("/(\\d+)/");
    private final SysUserMapper userMapper;
    private final UserRoleMapper userRoleMapper;
    private final RoleMapper roleMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final PermissionMapper permissionMapper;
    private final OrgNodeMapper orgNodeMapper;
    private final DataScopeResourceMapper resourceMapper;
    private final DataScopeRuleMapper ruleMapper;
    private final AccessGrantMapper accessGrantMapper;
    private final FieldPermissionMapper fieldPermissionMapper;

    public PermissionServiceImpl(SysUserMapper userMapper, UserRoleMapper userRoleMapper, RoleMapper roleMapper,
                                 RolePermissionMapper rolePermissionMapper, PermissionMapper permissionMapper,
                                 OrgNodeMapper orgNodeMapper, DataScopeResourceMapper resourceMapper,
                                 DataScopeRuleMapper ruleMapper, AccessGrantMapper accessGrantMapper,
                                 FieldPermissionMapper fieldPermissionMapper) {
        this.userMapper = userMapper;
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.permissionMapper = permissionMapper;
        this.orgNodeMapper = orgNodeMapper;
        this.resourceMapper = resourceMapper;
        this.ruleMapper = ruleMapper;
        this.accessGrantMapper = accessGrantMapper;
        this.fieldPermissionMapper = fieldPermissionMapper;
    }

    @Override
    public boolean check(long userId, String permissionCode) {
        return listPermissions(userId).contains(permissionCode);
    }

    @Override
    public boolean checkAll(long userId, Collection<String> codes) {
        return listPermissions(userId).containsAll(codes);
    }

    @Override
    public List<String> listPermissions(long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || Boolean.TRUE.equals(user.getDeleted())) {
            return List.of();
        }
        if (Boolean.TRUE.equals(user.getSuperAdmin())) {
            return permissionMapper.selectList(new LambdaQueryWrapper<Permission>()
                            .eq(Permission::getDeleted, false)).stream()
                    .map(Permission::getCode).sorted().toList();
        }
        Set<String> codes = new LinkedHashSet<>();
        Set<String> revoked = new HashSet<>();
        for (Role role : activeRoles(userId, currentOrgId())) {
            resolveRolePermissions(role, codes, revoked);
        }
        codes.removeAll(revoked);
        List<String> sorted = new ArrayList<>(codes);
        sorted.sort(Comparator.naturalOrder());
        return sorted;
    }

    @Override
    public List<MenuNodeDTO> menuTree(long userId) {
        SysUser user = userMapper.selectById(userId);
        boolean superAdmin = user != null && Boolean.TRUE.equals(user.getSuperAdmin());
        List<Permission> all = permissionMapper.selectList(new LambdaQueryWrapper<Permission>()
                .eq(Permission::getDeleted, false).eq(Permission::getStatus, "ENABLED"));
        Set<String> granted = superAdmin ? null : new LinkedHashSet<>(listPermissions(userId));
        Map<Long, Permission> included = new LinkedHashMap<>();
        for (Permission permission : all) {
            if ("MENU".equals(permission.getPermType())) {
                included.putIfAbsent(permission.getId(), permission);
            }
        }
        if (granted != null) {
            Set<Long> keep = new HashSet<>();
            Map<Long, Permission> byId = new HashMap<>();
            for (Permission permission : all) {
                byId.put(permission.getId(), permission);
            }
            for (Permission permission : all) {
                if (!"MENU".equals(permission.getPermType()) || !granted.contains(permission.getCode())) {
                    continue;
                }
                Permission cursor = permission;
                int depth = 0;
                while (cursor != null && depth++ < 32) {
                    keep.add(cursor.getId());
                    cursor = cursor.getParentId() == null ? null : byId.get(cursor.getParentId());
                }
            }
            included.keySet().retainAll(keep);
        }
        Map<Long, List<MenuNodeDTO>> children = new HashMap<>();
        List<MenuNodeDTO> roots = new ArrayList<>();
        for (Permission permission : included.values().stream()
                .sorted(Comparator.comparing(p -> p.getSortOrder() == null ? 0 : p.getSortOrder())).toList()) {
            MenuNodeDTO node = toMenu(permission);
            if (permission.getParentId() != null && included.containsKey(permission.getParentId())) {
                children.computeIfAbsent(permission.getParentId(), key -> new ArrayList<>()).add(node);
            } else {
                roots.add(node);
            }
        }
        attachMenuChildren(roots, children);
        return roots;
    }

    private MenuNodeDTO toMenu(Permission permission) {
        return new MenuNodeDTO(permission.getId(), permission.getCode(), permission.getName(),
                permission.getRoutePath(), permission.getIcon(),
                permission.getSortOrder() == null ? 0 : permission.getSortOrder(), new ArrayList<>());
    }

    private void attachMenuChildren(List<MenuNodeDTO> nodes, Map<Long, List<MenuNodeDTO>> children) {
        for (int i = 0; i < nodes.size(); i++) {
            MenuNodeDTO node = nodes.get(i);
            List<MenuNodeDTO> child = children.getOrDefault(node.id(), List.of());
            attachMenuChildren(child, children);
            nodes.set(i, new MenuNodeDTO(node.id(), node.code(), node.name(), node.routePath(),
                    node.icon(), node.sortOrder(), child));
        }
    }

    @Override
    public DataScopeDTO resolveDataScope(long userId, String resourceCode, Long orgId) {
        DataScopeResource resource = resourceMapper.selectOne(new LambdaQueryWrapper<DataScopeResource>()
                .eq(DataScopeResource::getResourceCode, resourceCode)
                .eq(DataScopeResource::getDeleted, false).last("LIMIT 1"));
        if (resource == null || !Boolean.TRUE.equals(resource.getEnabled())) {
            return new DataScopeDTO(resourceCode, "EMPTY_NO_RULE", null, null, null,
                    List.of(), null, false, "NONE", List.of());
        }
        SysUser user = userMapper.selectById(userId);
        if (user != null && Boolean.TRUE.equals(user.getSuperAdmin())) {
            return new DataScopeDTO(resourceCode, "ALL", resource.getOrgColumn(), resource.getOwnerColumn(),
                    resource.getDeptColumn(), List.of(), null, false, "SUPER_ADMIN", List.of());
        }
        Long ctxOrg = orgId != null ? orgId
                : (TenantContextHolder.get() == null ? null : TenantContextHolder.get().orgId());
        if (ctxOrg == null) {
            throw new BusinessException(IamErrorCode.TENANT_CONTEXT_MISSING);
        }
        Set<Long> subjectRoles = new HashSet<>();
        for (Role role : activeRoles(userId, ctxOrg)) {
            subjectRoles.add(role.getId());
        }
        Instant now = Instant.now();
        List<DataScopeRule> rules = ruleMapper.selectList(new LambdaQueryWrapper<DataScopeRule>()
                .eq(DataScopeRule::getResourceCode, resourceCode)
                .eq(DataScopeRule::getDeleted, false)).stream()
                .filter(rule -> rule.getSubjectId() != null
                        && (("USER".equals(rule.getSubjectType()) && rule.getSubjectId() == userId)
                        || ("ROLE".equals(rule.getSubjectType()) && subjectRoles.contains(rule.getSubjectId()))))
                .filter(rule -> (rule.getValidFrom() == null || !rule.getValidFrom().isAfter(now))
                        && (rule.getValidTo() == null || rule.getValidTo().isAfter(now)))
                .toList();
        Set<Long> orgIds = new TreeSet<>();
        Set<Long> deniedOrgs = new HashSet<>();
        boolean allowAll = false;
        boolean denyAll = false;
        Long owner = null;
        List<String> sources = new ArrayList<>();
        for (DataScopeRule rule : rules) {
            sources.add(rule.getSubjectType() + ":" + rule.getSubjectId());
            if ("DENY".equalsIgnoreCase(rule.getEffect())) {
                switch (rule.getScopeType() == null ? "" : rule.getScopeType()) {
                    case "ALL" -> denyAll = true;
                    case "ORG", "DEPT" -> deniedOrgs.add(ctxOrg);
                    case "ORG_AND_SUB", "DEPT_AND_SUB" -> deniedOrgs.addAll(subtreeIds(ctxOrg));
                    case "CUSTOM" -> deniedOrgs.addAll(parseIds(rule.getCustomOrgIds()));
                    default -> {
                    }
                }
                continue;
            }
            switch (rule.getScopeType() == null ? "" : rule.getScopeType()) {
                case "ALL" -> allowAll = true;
                case "SELF" -> {
                    if (resource.getOwnerColumn() == null) {
                        throw new BusinessException(IamErrorCode.DATA_SCOPE_RULE_NOT_FOUND);
                    }
                    owner = userId;
                }
                case "ORG" -> orgIds.add(ctxOrg);
                case "ORG_AND_SUB" -> orgIds.addAll(subtreeIds(ctxOrg));
                case "DEPT" -> orgIds.add(ctxOrg);
                case "DEPT_AND_SUB" -> orgIds.addAll(subtreeIds(ctxOrg));
                case "CUSTOM" -> orgIds.addAll(parseIds(rule.getCustomOrgIds()));
                default -> {
                }
            }
        }
        List<AccessGrant> grants = accessGrantMapper.selectList(new LambdaQueryWrapper<AccessGrant>()
                .eq(AccessGrant::getGranteeUserId, userId).eq(AccessGrant::getStatus, "ACTIVE")
                .eq(AccessGrant::getDeleted, false).and(w -> w.eq(AccessGrant::getResourceCode, resourceCode)
                        .or().eq(AccessGrant::getResourceCode, "*")));
        Set<String> businessIds = new LinkedHashSet<>();
        for (AccessGrant grant : grants) {
            if ((grant.getValidFrom() != null && grant.getValidFrom().isAfter(now))
                    || (grant.getValidTo() != null && !grant.getValidTo().isAfter(now))) {
                continue;
            }
            if (grant.getBusinessId() != null && !grant.getBusinessId().isBlank()) {
                businessIds.add(grant.getBusinessId());
                sources.add("GRANT:" + grant.getId());
                continue;
            }
            if (!"TEMP_DATA_SCOPE".equals(grant.getGrantType())) {
                continue;
            }
            orgIds.addAll(parseIds(grant.getOrgIds()));
            sources.add("GRANT:" + grant.getId());
        }
        orgIds.removeAll(deniedOrgs);
        if (rules.isEmpty() && sources.isEmpty()) {
            return new DataScopeDTO(resourceCode, "DENY_ALL", resource.getOrgColumn(),
                    resource.getOwnerColumn(), resource.getDeptColumn(), List.of(), null, true,
                    "NO_RULE", List.of());
        }
        if (denyAll && businessIds.isEmpty()) {
            return new DataScopeDTO(resourceCode, "DENY_ALL", resource.getOrgColumn(),
                    resource.getOwnerColumn(), resource.getDeptColumn(), List.of(), null, true,
                    String.join(",", sources), List.of());
        }
        if (denyAll) {
            return new DataScopeDTO(resourceCode, "CUSTOM", resource.getOrgColumn(),
                    resource.getOwnerColumn(), resource.getDeptColumn(), List.of(), null, false,
                    String.join(",", sources), List.copyOf(businessIds));
        }
        if (allowAll) {
            return new DataScopeDTO(resourceCode, "ALL", resource.getOrgColumn(), resource.getOwnerColumn(),
                    resource.getDeptColumn(), List.of(), owner, false, String.join(",", sources),
                    List.copyOf(businessIds));
        }
        String scopeType = owner != null && !orgIds.isEmpty() ? "ORG_AND_SELF"
                : owner != null ? "SELF" : "CUSTOM";
        return new DataScopeDTO(resourceCode, scopeType, resource.getOrgColumn(), resource.getOwnerColumn(),
                resource.getDeptColumn(), List.copyOf(orgIds), owner,
                orgIds.isEmpty() && owner == null && businessIds.isEmpty(),
                String.join(",", sources), List.copyOf(businessIds));
    }

    @Override
    public Map<String, FieldPermissionDTO> filterFields(long userId, String resourceCode, Collection<String> fields) {
        Map<String, FieldPermissionDTO> result = new LinkedHashMap<>();
        SysUser user = userMapper.selectById(userId);
        if (user != null && Boolean.TRUE.equals(user.getSuperAdmin())) {
            for (String field : fields) {
                result.put(field, new FieldPermissionDTO(resourceCode, field, true, true, null));
            }
            return result;
        }
        List<Long> roleIds = activeRoles(userId, currentOrgId()).stream().map(Role::getId).toList();
        Map<String, FieldPermissionDTO> denied = new HashMap<>();
        if (!roleIds.isEmpty()) {
            for (FieldPermission row : fieldPermissionMapper.selectList(new LambdaQueryWrapper<FieldPermission>()
                    .eq(FieldPermission::getResourceCode, resourceCode).in(FieldPermission::getRoleId, roleIds)
                    .eq(FieldPermission::getDeleted, false))) {
                if (Boolean.FALSE.equals(row.getVisible()) || Boolean.FALSE.equals(row.getEditable())
                        || row.getMaskType() != null) {
                    denied.put(row.getFieldName(), new FieldPermissionDTO(resourceCode, row.getFieldName(),
                            Boolean.TRUE.equals(row.getVisible()), Boolean.TRUE.equals(row.getEditable()),
                            row.getMaskType()));
                }
            }
        }
        for (String field : fields) {
            result.put(field, denied.getOrDefault(field, new FieldPermissionDTO(resourceCode, field, true, true, null)));
        }
        return result;
    }

    public List<Role> activeRoles(long userId, Long orgId) {
        Instant now = Instant.now();
        List<UserRole> links = userRoleMapper.selectList(new LambdaQueryWrapper<UserRole>()
                .eq(UserRole::getUserId, userId).eq(UserRole::getStatus, "ACTIVE")
                .eq(UserRole::getDeleted, false)).stream()
                .filter(link -> (link.getStartAt() == null || !link.getStartAt().isAfter(now))
                        && (link.getEndAt() == null || link.getEndAt().isAfter(now)))
                .toList();
        List<Role> roles = new ArrayList<>();
        for (UserRole link : links) {
            Role role = roleMapper.selectById(link.getRoleId());
            if (role == null || Boolean.TRUE.equals(role.getDeleted())
                    || !"ENABLED".equals(role.getStatus())) {
                continue;
            }
            if (!scopeMatches(link.getOrgScopeId(), orgId) || !scopeMatches(role.getOrgScopeId(), orgId)) {
                continue;
            }
            roles.add(role);
        }
        return roles;
    }

    public List<Role> roleChain(Role role) {
        List<Role> chain = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        Role cursor = role;
        int depth = 0;
        while (cursor != null) {
            if (!seen.add(cursor.getId()) || depth >= 5) {
                if (cursor.getId() != null && chain.size() >= 5) {
                    throw new BusinessException(IamErrorCode.ROLE_INHERIT_INVALID);
                }
            }
            chain.add(cursor);
            depth++;
            if ("NO_INHERIT".equals(cursor.getInheritMode()) || cursor.getParentId() == null) {
                break;
            }
            Role parent = roleMapper.selectById(cursor.getParentId());
            if (parent == null || Boolean.TRUE.equals(parent.getDeleted())) {
                throw new BusinessException(IamErrorCode.ROLE_INHERIT_INVALID);
            }
            if (seen.contains(parent.getId()) || depth >= 5) {
                throw new BusinessException(IamErrorCode.ROLE_INHERIT_INVALID);
            }
            cursor = parent;
        }
        return chain;
    }

    public void resolveRolePermissions(Role role, Set<String> grants, Set<String> revokes) {
        List<Long> roleIds = roleChain(role).stream().map(Role::getId).toList();
        List<RolePermission> entries = rolePermissionMapper.selectList(new LambdaQueryWrapper<RolePermission>()
                .in(RolePermission::getRoleId, roleIds).eq(RolePermission::getDeleted, false));
        Set<Long> permissionIds = new HashSet<>();
        for (RolePermission entry : entries) {
            permissionIds.add(entry.getPermissionId());
        }
        if (permissionIds.isEmpty()) {
            return;
        }
        Map<Long, String> codeById = new HashMap<>();
        for (Permission permission : permissionMapper.selectList(new LambdaQueryWrapper<Permission>()
                .in(Permission::getId, permissionIds).eq(Permission::getDeleted, false))) {
            codeById.put(permission.getId(), permission.getCode());
        }
        for (RolePermission entry : entries) {
            String code = codeById.get(entry.getPermissionId());
            if (code == null) {
                continue;
            }
            if ("REVOKE".equalsIgnoreCase(entry.getEffect())) {
                revokes.add(code);
            } else {
                grants.add(code);
            }
        }
    }

    public boolean scopeMatches(Long scopeId, Long orgId) {
        if (scopeId == null) {
            return true;
        }
        if (orgId == null) {
            return false;
        }
        if (scopeId.equals(orgId)) {
            return true;
        }
        OrgNode org = orgNodeMapper.selectById(orgId);
        return org != null && org.getPath() != null && org.getPath().contains("/" + scopeId + "/");
    }

    private Long currentOrgId() {
        return TenantContextHolder.get() == null ? null : TenantContextHolder.get().orgId();
    }

    private List<Long> subtreeIds(long nodeId) {
        OrgNode root = orgNodeMapper.selectById(nodeId);
        if (root == null || root.getPath() == null) {
            return List.of(nodeId);
        }
        String prefix = root.getPath();
        List<Long> ids = new ArrayList<>();
        ids.add(nodeId);
        for (OrgNode node : orgNodeMapper.selectList(new LambdaQueryWrapper<OrgNode>()
                .likeRight(OrgNode::getPath, prefix).eq(OrgNode::getDeleted, false))) {
            ids.add(node.getId());
        }
        return ids;
    }

    private static List<Long> parseIds(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        Matcher matcher = Pattern.compile("-?\\d+").matcher(text);
        while (matcher.find()) {
            ids.add(Long.parseLong(matcher.group()));
        }
        return ids;
    }
}
