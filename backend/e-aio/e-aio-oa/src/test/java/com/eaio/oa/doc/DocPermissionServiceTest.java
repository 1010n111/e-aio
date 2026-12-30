package com.eaio.oa.doc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.UserApi;
import com.eaio.oa.api.OaErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DocPermissionServiceTest {

    private DocPermissionMapper permissionMapper;
    private UserApi userApi;
    private OrgApi orgApi;
    private DocPermissionService service;

    @BeforeEach
    void setUp() {
        permissionMapper = mock(DocPermissionMapper.class);
        userApi = mock(UserApi.class);
        orgApi = mock(OrgApi.class);
        service = new DocPermissionService(permissionMapper, userApi, orgApi);
    }

    @Test
    void ownerHasManageWithoutGrantRows() {
        Doc doc = doc(1L, 100L, 1L, "PRIVATE");
        when(permissionMapper.selectList(any())).thenReturn(List.of());

        assertThat(service.resolve(doc, 100L, 1L)).isEqualTo(DocPermissionService.Level.MANAGE);
        assertThat(service.canManage(doc, 100L, 1L)).isTrue();
    }

    @Test
    void userGrantTakesMaxPermission() {
        Doc doc = doc(1L, 200L, 1L, "PRIVATE");
        when(permissionMapper.selectList(any())).thenReturn(List.of(
                permission(1L, "USER", 100L, "READ"),
                permission(2L, "USER", 100L, "WRITE")));

        assertThat(service.resolve(doc, 100L, 1L)).isEqualTo(DocPermissionService.Level.WRITE);
        assertThat(service.canRead(doc, 100L, 1L)).isTrue();
        assertThat(service.canManage(doc, 100L, 1L)).isFalse();
    }

    @Test
    void userManageGrantWins() {
        Doc doc = doc(1L, 200L, 1L, "PRIVATE");
        when(permissionMapper.selectList(any())).thenReturn(List.of(
                permission(1L, "USER", 100L, "READ"),
                permission(2L, "USER", 100L, "MANAGE")));

        assertThat(service.resolve(doc, 100L, 1L)).isEqualTo(DocPermissionService.Level.MANAGE);
    }

    @Test
    void orgGrantMatchesPrimaryOrg() {
        Doc doc = doc(1L, 200L, 1L, "PRIVATE");
        when(permissionMapper.selectList(any())).thenReturn(List.of(
                permission(1L, "ORG", 10L, "WRITE")));

        assertThat(service.resolve(doc, 100L, 10L)).isEqualTo(DocPermissionService.Level.WRITE);
        assertThat(service.resolve(doc, 100L, 11L)).isEqualTo(DocPermissionService.Level.NONE);
    }

    @Test
    void orgVisibilityGrantsReadToSameOrgOnly() {
        Doc sameOrg = doc(1L, 200L, 10L, "ORG");
        when(permissionMapper.selectList(any())).thenReturn(List.of());

        assertThat(service.resolve(sameOrg, 100L, 10L)).isEqualTo(DocPermissionService.Level.READ);
        assertThat(service.resolve(sameOrg, 100L, 11L)).isEqualTo(DocPermissionService.Level.NONE);
    }

    @Test
    void sharedVisibilityRequiresExplicitGrant() {
        Doc shared = doc(1L, 200L, 10L, "SHARED");
        when(permissionMapper.selectList(any())).thenReturn(List.of());

        assertThat(service.resolve(shared, 100L, 10L)).isEqualTo(DocPermissionService.Level.NONE);
        assertThat(service.canRead(shared, 100L, 10L)).isFalse();
    }

    @Test
    void privateVisibilityDeniesOtherUsers() {
        Doc privateDoc = doc(1L, 200L, 10L, "PRIVATE");
        when(permissionMapper.selectList(any())).thenReturn(List.of());

        assertThat(service.resolve(privateDoc, 100L, 10L)).isEqualTo(DocPermissionService.Level.NONE);
    }

    @Test
    void roleGrantIsStoredButNotEvaluated() {
        Doc doc = doc(1L, 200L, 10L, "PRIVATE");
        when(permissionMapper.selectList(any())).thenReturn(List.of(
                permission(1L, "ROLE", 900L, "MANAGE")));

        assertThat(service.resolve(doc, 100L, 10L)).isEqualTo(DocPermissionService.Level.NONE);
    }

    @Test
    void requireReadThrowsAccessDeniedWithoutExistenceLeak() {
        Doc doc = doc(1L, 200L, 10L, "PRIVATE");
        when(permissionMapper.selectList(any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.requireRead(doc, 100L, 10L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.DOC_ACCESS_DENIED.getCode());
        assertThatThrownBy(() -> service.requireManage(doc, 100L, 10L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.DOC_ACCESS_DENIED.getCode());
    }

    @Test
    void writeGrantCannotManage() {
        Doc doc = doc(1L, 200L, 1L, "PRIVATE");
        when(permissionMapper.selectList(any())).thenReturn(List.of(
                permission(1L, "USER", 100L, "WRITE")));

        assertThat(service.canWrite(doc, 100L, 1L)).isTrue();
        assertThat(service.canManage(doc, 100L, 1L)).isFalse();
    }

    private static Doc doc(Long id, Long ownerId, Long orgId, String visibility) {
        Doc doc = new Doc();
        doc.setId(id);
        doc.setOwnerId(ownerId);
        doc.setOrgId(orgId);
        doc.setVisibility(visibility);
        doc.setStatus("ACTIVE");
        return doc;
    }

    private static DocPermission permission(Long id, String type, Long subjectId, String level) {
        DocPermission permission = new DocPermission();
        permission.setId(id);
        permission.setDocId(1L);
        permission.setSubjectType(type);
        permission.setSubjectId(subjectId);
        permission.setPermission(level);
        return permission;
    }
}
