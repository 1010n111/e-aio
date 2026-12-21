package com.eaio.iam.application.rbac;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.eaio.iam.api.dto.DataScopeDTO;
import com.eaio.iam.infrastructure.persistence.entity.AccessGrant;
import com.eaio.iam.infrastructure.persistence.entity.DataScopeResource;
import com.eaio.iam.infrastructure.persistence.entity.DataScopeRule;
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
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PermissionServiceGrantTest {

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        for (Class<?> entity : List.of(DataScopeResource.class, DataScopeRule.class, SysUser.class,
                UserRole.class, AccessGrant.class)) {
            TableInfoHelper.initTableInfo(assistant, entity);
        }
    }

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final UserRoleMapper userRoleMapper = mock(UserRoleMapper.class);
    private final RoleMapper roleMapper = mock(RoleMapper.class);
    private final RolePermissionMapper rolePermissionMapper = mock(RolePermissionMapper.class);
    private final PermissionMapper permissionMapper = mock(PermissionMapper.class);
    private final OrgNodeMapper orgNodeMapper = mock(OrgNodeMapper.class);
    private final DataScopeResourceMapper resourceMapper = mock(DataScopeResourceMapper.class);
    private final DataScopeRuleMapper ruleMapper = mock(DataScopeRuleMapper.class);
    private final AccessGrantMapper accessGrantMapper = mock(AccessGrantMapper.class);
    private final FieldPermissionMapper fieldPermissionMapper = mock(FieldPermissionMapper.class);
    private final PermissionServiceImpl service = new PermissionServiceImpl(userMapper, userRoleMapper,
            roleMapper, rolePermissionMapper, permissionMapper, orgNodeMapper, resourceMapper, ruleMapper,
            accessGrantMapper, fieldPermissionMapper);

    @BeforeEach
    void setUpResourceAndUser() {
        DataScopeResource resource = new DataScopeResource();
        resource.setResourceCode("finance:payment");
        resource.setOrgColumn("org_id");
        resource.setOwnerColumn("created_by");
        resource.setEnabled(true);
        resource.setDeleted(false);
        when(resourceMapper.selectOne(any())).thenReturn(resource);
        SysUser user = new SysUser();
        user.setId(3001L);
        user.setStatus("ACTIVE");
        user.setDeleted(false);
        user.setSuperAdmin(false);
        when(userMapper.selectById(3001L)).thenReturn(user);
        when(userRoleMapper.selectList(any())).thenReturn(List.of());
        when(ruleMapper.selectList(any())).thenReturn(List.of());
        when(accessGrantMapper.selectList(any())).thenReturn(List.of());
    }

    @Test
    void businessGrantMakesOnlyThatBusinessIdVisibleWithoutRules() {
        when(accessGrantMapper.selectList(any())).thenReturn(List.of(grant("9001", "APPROVAL_CROSS_ORG")));

        DataScopeDTO scope = service.resolveDataScope(3001L, "finance:payment", 10L);

        assertFalse(scope.deny());
        assertEquals("CUSTOM", scope.scopeType());
        assertEquals(List.of("9001"), scope.businessIds());
        assertTrue(scope.orgIds().isEmpty());
        assertTrue(scope.source().contains("GRANT:77"));
    }

    @Test
    void noRulesAndNoGrantsStillDeniesAll() {
        DataScopeDTO scope = service.resolveDataScope(3001L, "finance:payment", 10L);

        assertTrue(scope.deny());
        assertEquals("DENY_ALL", scope.scopeType());
        assertTrue(scope.businessIds().isEmpty());
    }

    @Test
    void expiredGrantIsIgnoredAfterRulesRemoval() {
        AccessGrant expired = grant("9001", "APPROVAL_CROSS_ORG");
        expired.setValidTo(Instant.now().minusSeconds(60));
        when(accessGrantMapper.selectList(any())).thenReturn(List.of(expired));

        DataScopeDTO scope = service.resolveDataScope(3001L, "finance:payment", 10L);

        assertTrue(scope.deny());
        assertEquals("DENY_ALL", scope.scopeType());
        assertTrue(scope.businessIds().isEmpty());
    }

    @Test
    void orgRuleAndBusinessGrantAreMerged() {
        DataScopeRule rule = new DataScopeRule();
        rule.setId(1L);
        rule.setSubjectType("USER");
        rule.setSubjectId(3001L);
        rule.setResourceCode("finance:payment");
        rule.setScopeType("ORG");
        rule.setEffect("ALLOW");
        rule.setDeleted(false);
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));
        when(accessGrantMapper.selectList(any())).thenReturn(List.of(grant("9002", "APPROVAL_CROSS_ORG")));

        DataScopeDTO scope = service.resolveDataScope(3001L, "finance:payment", 10L);

        assertFalse(scope.deny());
        assertEquals(List.of(10L), scope.orgIds());
        assertEquals(List.of("9002"), scope.businessIds());
    }

    private static AccessGrant grant(String businessId, String type) {
        AccessGrant grant = new AccessGrant();
        grant.setId(77L);
        grant.setGranteeUserId(3001L);
        grant.setGrantType(type);
        grant.setResourceCode("finance:payment");
        grant.setBusinessId(businessId);
        grant.setValidFrom(Instant.now().minusSeconds(3600));
        grant.setValidTo(Instant.now().plusSeconds(24 * 3600));
        grant.setStatus("ACTIVE");
        grant.setDeleted(false);
        return grant;
    }
}
