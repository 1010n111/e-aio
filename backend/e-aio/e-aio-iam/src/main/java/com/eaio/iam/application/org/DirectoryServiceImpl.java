package com.eaio.iam.application.org;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.iam.api.DirectoryApi;
import com.eaio.iam.infrastructure.persistence.entity.OrgNode;
import com.eaio.iam.infrastructure.persistence.entity.Position;
import com.eaio.iam.infrastructure.persistence.entity.Role;
import com.eaio.iam.infrastructure.persistence.entity.SysUser;
import com.eaio.iam.infrastructure.persistence.entity.UserOrg;
import com.eaio.iam.infrastructure.persistence.entity.UserRole;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.PositionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.RoleMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserOrgMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserRoleMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class DirectoryServiceImpl implements DirectoryApi {

    private final SysUserMapper userMapper;
    private final UserRoleMapper userRoleMapper;
    private final RoleMapper roleMapper;
    private final UserOrgMapper userOrgMapper;
    private final PositionMapper positionMapper;
    private final OrgNodeMapper orgNodeMapper;

    public DirectoryServiceImpl(SysUserMapper userMapper, UserRoleMapper userRoleMapper, RoleMapper roleMapper,
                                UserOrgMapper userOrgMapper, PositionMapper positionMapper,
                                OrgNodeMapper orgNodeMapper) {
        this.userMapper = userMapper;
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
        this.userOrgMapper = userOrgMapper;
        this.positionMapper = positionMapper;
        this.orgNodeMapper = orgNodeMapper;
    }

    @Override
    public List<Long> listUserIdsByRole(String roleCode, long orgId, boolean includeChildren) {
        if (roleCode == null || roleCode.isBlank()) {
            return List.of();
        }
        Role role = roleMapper.selectOne(new LambdaQueryWrapper<Role>()
                .eq(Role::getCode, roleCode).eq(Role::getDeleted, false).last("LIMIT 1"));
        if (role == null || !"ENABLED".equals(role.getStatus())) {
            return List.of();
        }
        Set<Long> scope = orgScope(orgId, includeChildren);
        Instant now = Instant.now();
        List<UserRole> links = userRoleMapper.selectList(new LambdaQueryWrapper<UserRole>()
                        .eq(UserRole::getRoleId, role.getId()).eq(UserRole::getStatus, "ACTIVE")
                        .eq(UserRole::getDeleted, false)).stream()
                .filter(link -> (link.getStartAt() == null || !link.getStartAt().isAfter(now))
                        && (link.getEndAt() == null || link.getEndAt().isAfter(now)))
                .filter(link -> scope == null || link.getOrgScopeId() == null || scope.contains(link.getOrgScopeId()))
                .toList();
        Set<Long> candidates = links.stream().map(UserRole::getUserId).filter(id -> id != null)
                .collect(Collectors.toCollection(TreeSet::new));
        return activeUsersInScope(candidates, scope);
    }

    @Override
    public List<Long> listUserIdsByPositionLevel(long orgId, boolean includeChildren, short minLevel) {
        Set<Long> scope = orgScope(orgId, includeChildren);
        List<Long> positionIds = positionMapper.selectList(new LambdaQueryWrapper<Position>()
                        .eq(Position::getDeleted, false).eq(Position::getStatus, "ENABLED")
                        .ge(Position::getPositionLevel, (int) minLevel)).stream()
                .map(Position::getId).toList();
        if (positionIds.isEmpty()) {
            return List.of();
        }
        List<UserOrg> links = userOrgMapper.selectList(new LambdaQueryWrapper<UserOrg>()
                        .eq(UserOrg::getStatus, "ACTIVE").eq(UserOrg::getDeleted, false)
                        .in(UserOrg::getPositionId, positionIds))
                .stream().filter(link -> scope == null || scope.contains(link.getOrgId())).toList();
        Set<Long> candidates = links.stream().map(UserOrg::getUserId).filter(id -> id != null)
                .collect(Collectors.toCollection(TreeSet::new));
        return activeUsersInScope(candidates, scope);
    }

    @Override
    public short getUserPositionLevel(long userId) {
        List<UserOrg> assignments = activeAssignments(userId);
        UserOrg assignment = assignments.stream()
                .filter(link -> Boolean.TRUE.equals(link.getIsPrimary()))
                .findFirst()
                .orElse(assignments.stream().findFirst().orElse(null));
        if (assignment == null || assignment.getPositionId() == null) {
            return 0;
        }
        Position position = positionMapper.selectById(assignment.getPositionId());
        if (position == null || Boolean.TRUE.equals(position.getDeleted())
                || position.getPositionLevel() == null) {
            return 0;
        }
        return (short) Math.max(0, position.getPositionLevel());
    }

    @Override
    public Long getUserPrimaryOrgId(long userId) {
        List<UserOrg> assignments = activeAssignments(userId);
        return assignments.stream().filter(link -> Boolean.TRUE.equals(link.getIsPrimary()))
                .map(UserOrg::getOrgId).findFirst()
                .orElseGet(() -> assignments.stream().map(UserOrg::getOrgId).findFirst().orElse(null));
    }

    private List<UserOrg> activeAssignments(long userId) {
        return userOrgMapper.selectList(new LambdaQueryWrapper<UserOrg>()
                .eq(UserOrg::getUserId, userId).eq(UserOrg::getStatus, "ACTIVE")
                .eq(UserOrg::getDeleted, false));
    }

    private List<Long> activeUsersInScope(Set<Long> candidates, Set<Long> scope) {
        if (candidates.isEmpty()) {
            return List.of();
        }
        Set<Long> active = userMapper.selectBatchIds(candidates).stream()
                .filter(user -> !Boolean.TRUE.equals(user.getDeleted()) && "ACTIVE".equals(user.getStatus()))
                .map(SysUser::getId).collect(Collectors.toSet());
        if (active.isEmpty()) {
            return List.of();
        }
        if (scope == null) {
            return active.stream().sorted().toList();
        }
        Set<Long> allowed = activeAndInScope(active, scope);
        return active.stream().filter(allowed::contains).sorted().toList();
    }

    private Set<Long> activeAndInScope(Set<Long> active, Set<Long> scope) {
        if (scope == null) {
            return active;
        }
        return userOrgMapper.selectList(new LambdaQueryWrapper<UserOrg>()
                        .in(UserOrg::getUserId, active).eq(UserOrg::getStatus, "ACTIVE")
                        .eq(UserOrg::getDeleted, false).in(UserOrg::getOrgId, scope)).stream()
                .map(UserOrg::getUserId).collect(Collectors.toCollection(HashSet::new));
    }

    private Set<Long> orgScope(long orgId, boolean includeChildren) {
        if (orgId <= 0) {
            return null;
        }
        if (!includeChildren) {
            return Set.of(orgId);
        }
        OrgNode node = orgNodeMapper.selectById(orgId);
        Set<Long> ids = new TreeSet<>();
        ids.add(orgId);
        if (node == null || node.getPath() == null || node.getPath().isBlank()) {
            return ids;
        }
        for (OrgNode child : orgNodeMapper.selectList(new LambdaQueryWrapper<OrgNode>()
                .likeRight(OrgNode::getPath, node.getPath()).eq(OrgNode::getDeleted, false))) {
            ids.add(child.getId());
        }
        return ids;
    }
}
