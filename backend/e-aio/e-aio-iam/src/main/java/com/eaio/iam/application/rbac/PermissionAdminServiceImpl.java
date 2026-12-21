package com.eaio.iam.application.rbac;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.MenuNodeDTO;
import com.eaio.iam.api.dto.PermissionDTO;
import com.eaio.iam.api.dto.PermissionQuery;
import com.eaio.iam.api.dto.PermissionSaveCmd;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.infrastructure.persistence.entity.Permission;
import com.eaio.iam.infrastructure.persistence.entity.RolePermission;
import com.eaio.iam.infrastructure.persistence.mapper.PermissionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.RolePermissionMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class PermissionAdminServiceImpl {

    private static final Set<String> PERM_TYPES = Set.of("MENU", "BUTTON", "API", "DATA");

    private final PermissionMapper permissionMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final IdGenerator idGenerator;

    public PermissionAdminServiceImpl(PermissionMapper permissionMapper,
                                      RolePermissionMapper rolePermissionMapper, IdGenerator idGenerator) {
        this.permissionMapper = permissionMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.idGenerator = idGenerator;
    }

    public PermissionDTO get(long id) {
        Permission permission = permissionMapper.selectById(id);
        if (permission == null || Boolean.TRUE.equals(permission.getDeleted())) {
            return null;
        }
        return toDto(permission);
    }

    public PageResult<PermissionDTO> getPage(PermissionQuery query) {
        int pageNum = Math.max(1, query == null ? 1 : query.pageNum());
        int pageSize = Math.min(200, Math.max(1, query == null ? 20 : query.pageSize()));
        LambdaQueryWrapper<Permission> wrapper = new LambdaQueryWrapper<Permission>()
                .eq(Permission::getDeleted, false);
        if (query != null) {
            if (query.keyword() != null && !query.keyword().isBlank()) {
                wrapper.and(w -> w.like(Permission::getCode, query.keyword())
                        .or().like(Permission::getName, query.keyword()));
            }
            if (query.module() != null && !query.module().isBlank()) {
                wrapper.eq(Permission::getModule, query.module());
            }
            if (query.permType() != null && !query.permType().isBlank()) {
                wrapper.eq(Permission::getPermType, query.permType());
            }
        }
        applyOrder(wrapper, query == null ? null : query.orderBy());
        Page<Permission> page = permissionMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        return PageResult.from(pageNum, pageSize, page.getTotal(),
                page.getRecords().stream().map(this::toDto).toList());
    }

    public List<MenuNodeDTO> tree() {
        List<Permission> all = permissionMapper.selectList(new LambdaQueryWrapper<Permission>()
                .eq(Permission::getDeleted, false)
                .orderByAsc(Permission::getSortOrder).orderByAsc(Permission::getCode));
        Map<Long, Permission> byId = new HashMap<>();
        for (Permission permission : all) {
            byId.put(permission.getId(), permission);
        }
        Map<Long, List<Permission>> children = new HashMap<>();
        List<Permission> roots = new ArrayList<>();
        for (Permission permission : all) {
            Long parentId = permission.getParentId();
            if (parentId == null || !byId.containsKey(parentId)) {
                roots.add(permission);
            } else {
                children.computeIfAbsent(parentId, key -> new ArrayList<>()).add(permission);
            }
        }
        List<MenuNodeDTO> result = new ArrayList<>();
        for (Permission root : roots) {
            result.add(toNode(root, children, new HashSet<>()));
        }
        return result;
    }

    @Transactional
    public long add(PermissionSaveCmd cmd) {
        String code = requireCode(cmd.code());
        String name = requireName(cmd.name());
        String permType = requirePermType(cmd.permType());
        validateParent(cmd.parentId(), null);
        if (permissionMapper.selectCount(new LambdaQueryWrapper<Permission>()
                .eq(Permission::getCode, code).eq(Permission::getDeleted, false)) > 0) {
            throw new BusinessException(IamErrorCode.PERMISSION_CODE_DUPLICATED);
        }
        Instant now = Instant.now();
        Long operator = currentUserId();
        Permission permission = new Permission();
        permission.setId(idGenerator.nextId());
        permission.setCode(code);
        permission.setName(name);
        permission.setPermType(permType);
        permission.setParentId(cmd.parentId());
        permission.setModule(cmd.module() == null || cmd.module().isBlank() ? "iam" : cmd.module().trim());
        permission.setRoutePath(cmd.routePath());
        permission.setIcon(cmd.icon());
        permission.setSortOrder(cmd.sortOrder() == null ? 0 : cmd.sortOrder());
        permission.setStatus("ENABLED");
        permission.setCreatedAt(now);
        permission.setCreatedBy(operator);
        permission.setUpdatedAt(now);
        permission.setUpdatedBy(operator);
        permission.setVersion(0);
        permission.setDeleted(false);
        permissionMapper.insert(permission);
        return permission.getId();
    }

    @Transactional
    public void up(PermissionSaveCmd cmd) {
        if (cmd.id() == null) {
            throw new BusinessException(IamErrorCode.PERMISSION_NOT_FOUND);
        }
        Permission permission = permissionMapper.selectById(cmd.id());
        if (permission == null || Boolean.TRUE.equals(permission.getDeleted())) {
            throw new BusinessException(IamErrorCode.PERMISSION_NOT_FOUND);
        }
        String code = requireCode(cmd.code());
        String name = requireName(cmd.name());
        String permType = requirePermType(cmd.permType());
        validateParent(cmd.parentId(), permission.getId());
        if (permissionMapper.selectCount(new LambdaQueryWrapper<Permission>()
                .eq(Permission::getCode, code).ne(Permission::getId, permission.getId())
                .eq(Permission::getDeleted, false)) > 0) {
            throw new BusinessException(IamErrorCode.PERMISSION_CODE_DUPLICATED);
        }
        permissionMapper.update(null, new LambdaUpdateWrapper<Permission>()
                .eq(Permission::getId, permission.getId())
                .set(Permission::getCode, code)
                .set(Permission::getName, name)
                .set(Permission::getPermType, permType)
                .set(Permission::getParentId, cmd.parentId())
                .set(Permission::getModule, cmd.module() == null || cmd.module().isBlank() ? "iam" : cmd.module().trim())
                .set(Permission::getRoutePath, cmd.routePath())
                .set(Permission::getIcon, cmd.icon())
                .set(Permission::getSortOrder, cmd.sortOrder() == null ? 0 : cmd.sortOrder())
                .set(Permission::getUpdatedAt, Instant.now())
                .set(Permission::getUpdatedBy, currentUserId()));
    }

    @Transactional
    public void del(long id) {
        Permission permission = permissionMapper.selectById(id);
        if (permission == null || Boolean.TRUE.equals(permission.getDeleted())) {
            throw new BusinessException(IamErrorCode.PERMISSION_NOT_FOUND);
        }
        if (permissionMapper.selectCount(new LambdaQueryWrapper<Permission>()
                .eq(Permission::getParentId, id).eq(Permission::getDeleted, false)) > 0
                || rolePermissionMapper.selectCount(new LambdaQueryWrapper<RolePermission>()
                .eq(RolePermission::getPermissionId, id).eq(RolePermission::getDeleted, false)) > 0) {
            throw new BusinessException(IamErrorCode.PERMISSION_IN_USE);
        }
        permissionMapper.update(null, new LambdaUpdateWrapper<Permission>()
                .eq(Permission::getId, id)
                .set(Permission::getDeleted, true)
                .set(Permission::getUpdatedAt, Instant.now())
                .set(Permission::getUpdatedBy, currentUserId()));
    }

    private void validateParent(Long parentId, Long selfId) {
        if (parentId == null) {
            return;
        }
        if (parentId.equals(selfId)) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "父权限不能是自身");
        }
        Permission parent = permissionMapper.selectById(parentId);
        if (parent == null || Boolean.TRUE.equals(parent.getDeleted())) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "父权限不存在");
        }
        if (selfId != null) {
            Set<Long> visited = new HashSet<>();
            Long cursor = parent.getParentId();
            while (cursor != null && visited.add(cursor)) {
                if (cursor.equals(selfId)) {
                    throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "父权限不能是自身的下级");
                }
                Permission ancestor = permissionMapper.selectById(cursor);
                cursor = ancestor == null ? null : ancestor.getParentId();
            }
        }
    }

    private MenuNodeDTO toNode(Permission permission, Map<Long, List<Permission>> children, Set<Long> seen) {
        List<MenuNodeDTO> nodes = new ArrayList<>();
        if (seen.add(permission.getId())) {
            for (Permission child : children.getOrDefault(permission.getId(), List.of())) {
                nodes.add(toNode(child, children, seen));
            }
        }
        return new MenuNodeDTO(permission.getId(), permission.getCode(), permission.getName(),
                permission.getRoutePath(), permission.getIcon(),
                permission.getSortOrder() == null ? 0 : permission.getSortOrder(), nodes);
    }

    private PermissionDTO toDto(Permission permission) {
        return new PermissionDTO(permission.getId(), permission.getCode(), permission.getName(),
                permission.getPermType(), permission.getParentId(), permission.getModule(),
                permission.getRoutePath(), permission.getIcon(),
                permission.getSortOrder() == null ? 0 : permission.getSortOrder());
    }

    private void applyOrder(LambdaQueryWrapper<Permission> wrapper, String orderBy) {
        String key = "sortOrder";
        boolean desc = false;
        if (orderBy != null && !orderBy.isBlank()) {
            String[] parts = orderBy.trim().split("\\s+");
            key = parts[0];
            desc = parts.length > 1 && "desc".equalsIgnoreCase(parts[1]);
        }
        switch (key) {
            case "code" -> {
                if (desc) {
                    wrapper.orderByDesc(Permission::getCode);
                } else {
                    wrapper.orderByAsc(Permission::getCode);
                }
            }
            case "module" -> {
                if (desc) {
                    wrapper.orderByDesc(Permission::getModule);
                } else {
                    wrapper.orderByAsc(Permission::getModule);
                }
            }
            case "permType" -> {
                if (desc) {
                    wrapper.orderByDesc(Permission::getPermType);
                } else {
                    wrapper.orderByAsc(Permission::getPermType);
                }
            }
            case "createdAt" -> {
                if (desc) {
                    wrapper.orderByDesc(Permission::getCreatedAt);
                } else {
                    wrapper.orderByAsc(Permission::getCreatedAt);
                }
            }
            default -> {
                if (desc) {
                    wrapper.orderByDesc(Permission::getSortOrder);
                } else {
                    wrapper.orderByAsc(Permission::getSortOrder);
                }
            }
        }
        wrapper.orderByAsc(Permission::getCode);
    }

    private static String requireCode(String code) {
        if (code == null || code.isBlank()) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "权限编码不能为空");
        }
        return code.trim();
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "权限名称不能为空");
        }
        return name.trim();
    }

    private static String requirePermType(String permType) {
        if (permType == null || !PERM_TYPES.contains(permType)) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "权限类型不合法");
        }
        return permType;
    }

    private static Long currentUserId() {
        return TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
    }
}
