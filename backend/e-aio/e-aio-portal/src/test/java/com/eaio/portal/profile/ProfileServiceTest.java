package com.eaio.portal.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.AuthnApi;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.OrgNodeDTO;
import com.eaio.iam.api.dto.UserDTO;
import com.eaio.iam.api.dto.UserOrgDTO;
import com.eaio.portal.api.PortalErrorCode;
import com.eaio.portal.api.dto.ProfileBriefDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ProfileServiceTest {

    private UserApi userApi;
    private OrgApi orgApi;
    private AuthnApi authnApi;
    private ProfileService profileService;

    @BeforeEach
    void setUp() {
        userApi = mock(UserApi.class);
        orgApi = mock(OrgApi.class);
        authnApi = mock(AuthnApi.class);
        profileService = new ProfileService(userApi, orgApi, authnApi);
    }

    @Test
    @DisplayName("资料映射取主组织名称，不暴露密码字段")
    void mapsPrimaryOrg() {
        Instant lastLogin = Instant.parse("2026-12-30T01:02:03Z");
        when(userApi.get(7L)).thenReturn(Optional.of(user(7L,
                List.of(new UserOrgDTO(20L, "旧名称", false, "ACTIVE"),
                        new UserOrgDTO(10L, "主组织", true, "ACTIVE")), lastLogin)));
        when(orgApi.get(10L)).thenReturn(Optional.of(org(10L, "最新主组织")));

        ProfileBriefDTO dto = profileService.get(7L);

        assertThat(dto.userId()).isEqualTo(7L);
        assertThat(dto.username()).isEqualTo("alice");
        assertThat(dto.nickname()).isEqualTo("爱丽丝");
        assertThat(dto.email()).isEqualTo("alice@example.com");
        assertThat(dto.mobile()).isEqualTo("13800000000");
        assertThat(dto.orgId()).isEqualTo(10L);
        assertThat(dto.orgName()).isEqualTo("最新主组织");
        assertThat(dto.lastLoginAt()).isEqualTo(lastLogin);
    }

    @Test
    @DisplayName("无 primaryOrg 时主组织字段降级为 null，OrgApi 不被调用")
    void fallsBackWhenNoPrimaryOrg() {
        when(userApi.get(7L)).thenReturn(Optional.of(user(7L,
                List.of(new UserOrgDTO(20L, "普通组织", false, "ACTIVE")), null)));

        ProfileBriefDTO dto = profileService.get(7L);

        assertThat(dto.orgId()).isNull();
        assertThat(dto.orgName()).isNull();
        assertThat(dto.lastLoginAt()).isNull();
    }

    @Test
    @DisplayName("主组织 OrgApi 不可用时降级为 UserDTO 中的组织名")
    void fallsBackWhenOrgApiFails() {
        when(userApi.get(7L)).thenReturn(Optional.of(user(7L,
                List.of(new UserOrgDTO(10L, "主组织", true, "ACTIVE")), null)));
        when(orgApi.get(10L)).thenThrow(new IllegalStateException("org api down"));

        assertThat(profileService.get(7L).orgName()).isEqualTo("主组织");
    }

    @Test
    @DisplayName("用户不存在返回 10002")
    void missingUserRejected() {
        when(userApi.get(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> profileService.get(99L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(10002);
    }

    @Test
    @DisplayName("改密委托 AuthnApi 并原样透传 iam 业务错误码")
    void changePasswordPropagatesIamError() {
        doThrow(new BusinessException(IamErrorCode.PASSWORD_POLICY_VIOLATION, "原密码不正确"))
                .when(authnApi).changePassword(7L, "wrong", "NewPassword123");

        assertThatThrownBy(() -> profileService.changePassword(7L, "wrong", "NewPassword123"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(21008);
    }

    @Test
    @DisplayName("改密成功透传调用")
    void changePasswordDelegates() {
        profileService.changePassword(7L, "OldPassword123", "NewPassword123");

        verify(authnApi).changePassword(7L, "OldPassword123", "NewPassword123");
    }

    @Test
    @DisplayName("资料修改固定返回 27018")
    void updateUnsupported() {
        assertThatThrownBy(() -> profileService.update(7L, Map.of("nickname", "新名字")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.PROFILE_UPDATE_UNSUPPORTED.getCode());
    }

    private static UserDTO user(long id, List<UserOrgDTO> orgs, Instant lastLoginAt) {
        return new UserDTO(id, "alice", "爱丽丝", "爱丽丝", "13800000000", "alice@example.com",
                "INTERNAL", "ACTIVE", false, false, "LOCAL", lastLoginAt, null, orgs, List.of());
    }

    private static OrgNodeDTO org(long id, String name) {
        return new OrgNodeDTO(id, "ORG-1", name, name, "DEPT", null, "/", 1, "ACTIVE", null, 0);
    }
}
