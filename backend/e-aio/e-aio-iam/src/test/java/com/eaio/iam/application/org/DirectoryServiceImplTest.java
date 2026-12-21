package com.eaio.iam.application.org;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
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
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DirectoryServiceImplTest {

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        for (Class<?> entity : List.of(Role.class, OrgNode.class, UserRole.class, UserOrg.class,
                Position.class, SysUser.class)) {
            TableInfoHelper.initTableInfo(assistant, entity);
        }
    }

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final UserRoleMapper userRoleMapper = mock(UserRoleMapper.class);
    private final RoleMapper roleMapper = mock(RoleMapper.class);
    private final UserOrgMapper userOrgMapper = mock(UserOrgMapper.class);
    private final PositionMapper positionMapper = mock(PositionMapper.class);
    private final OrgNodeMapper orgNodeMapper = mock(OrgNodeMapper.class);
    private final DirectoryServiceImpl service = new DirectoryServiceImpl(userMapper, userRoleMapper,
            roleMapper, userOrgMapper, positionMapper, orgNodeMapper);

    @Test
    void listUserIdsByRoleKeepsOnlyActiveUsersInOrgScope() {
        Role role = role(5L, "FINANCE_MANAGER");
        when(roleMapper.selectOne(any())).thenReturn(role);
        OrgNode org = new OrgNode();
        org.setId(10L);
        org.setPath("/1/10/");
        when(orgNodeMapper.selectById(10L)).thenReturn(org);
        OrgNode child = new OrgNode();
        child.setId(20L);
        child.setPath("/1/10/20/");
        when(orgNodeMapper.selectList(any())).thenReturn(List.of(org, child));
        when(userRoleMapper.selectList(any())).thenReturn(List.of(
                userRole(101L, 10L), userRole(102L, 30L), userRole(103L, null)));
        when(userMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                user(101L, "ACTIVE"), user(103L, "DISABLED")));
        when(userOrgMapper.selectList(any())).thenReturn(List.of(
                userOrg(101L, 10L, null, false), userOrg(102L, 20L, null, false)));

        List<Long> result = service.listUserIdsByRole("FINANCE_MANAGER", 10L, true);

        assertEquals(List.of(101L), result);
    }

    @Test
    void listUserIdsByRoleReturnsEmptyForMissingOrDisabledRole() {
        when(roleMapper.selectOne(any())).thenReturn(null);
        assertEquals(List.of(), service.listUserIdsByRole("NOPE", 10L, false));
        Role disabled = role(5L, "X");
        disabled.setStatus("DISABLED");
        when(roleMapper.selectOne(any())).thenReturn(disabled);
        assertEquals(List.of(), service.listUserIdsByRole("X", 10L, false));
    }

    @Test
    void listUserIdsByPositionLevelFiltersEnabledPositionsAndActiveUsers() {
        when(positionMapper.selectList(any())).thenReturn(List.of(
                position(7L, 3), position(8L, 5)));
        when(userOrgMapper.selectList(any())).thenReturn(List.of(
                userOrg(201L, 1L, 7L, false), userOrg(202L, 2L, 8L, false),
                userOrg(203L, 3L, 8L, false)));
        when(userMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                user(201L, "ACTIVE"), user(202L, "ACTIVE"), user(203L, "LOCKED")));

        List<Long> result = service.listUserIdsByPositionLevel(0L, false, (short) 3);

        assertEquals(List.of(201L, 202L), result);
    }

    @Test
    void getUserPrimaryOrgIdPrefersPrimaryAssignment() {
        when(userOrgMapper.selectList(any())).thenReturn(List.of(
                userOrg(301L, 30L, null, false), userOrg(301L, 10L, null, true)));
        assertEquals(10L, service.getUserPrimaryOrgId(301L));
    }

    @Test
    void getUserPrimaryOrgIdReturnsNullWhenNoActiveAssignment() {
        when(userOrgMapper.selectList(any())).thenReturn(List.of());
        assertNull(service.getUserPrimaryOrgId(301L));
    }

    @Test
    void getUserPositionLevelUsesPrimaryAssignment() {
        when(userOrgMapper.selectList(any())).thenReturn(List.of(
                userOrg(401L, 10L, 7L, true), userOrg(401L, 20L, 8L, false)));
        when(positionMapper.selectById(7L)).thenReturn(position(7L, 4));
        assertEquals((short) 4, service.getUserPositionLevel(401L));
    }

    private static Role role(Long id, String code) {
        Role role = new Role();
        role.setId(id);
        role.setCode(code);
        role.setStatus("ENABLED");
        role.setDeleted(false);
        return role;
    }

    private static Position position(Long id, int level) {
        Position position = new Position();
        position.setId(id);
        position.setPositionLevel(level);
        position.setStatus("ENABLED");
        position.setDeleted(false);
        return position;
    }

    private static SysUser user(Long id, String status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setStatus(status);
        user.setDeleted(false);
        return user;
    }

    private static UserRole userRole(Long userId, Long orgScopeId) {
        UserRole link = new UserRole();
        link.setUserId(userId);
        link.setRoleId(5L);
        link.setOrgScopeId(orgScopeId);
        link.setStatus("ACTIVE");
        link.setDeleted(false);
        return link;
    }

    private static UserOrg userOrg(Long userId, Long orgId, Long positionId, boolean primary) {
        UserOrg link = new UserOrg();
        link.setUserId(userId);
        link.setOrgId(orgId);
        link.setPositionId(positionId);
        link.setIsPrimary(primary);
        link.setStatus("ACTIVE");
        link.setDeleted(false);
        return link;
    }
}
