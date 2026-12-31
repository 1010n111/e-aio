package com.eaio.portal.profile;

import java.util.Map;

import com.eaio.common.api.ErrorCode;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.AuthnApi;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.OrgNodeDTO;
import com.eaio.iam.api.dto.UserDTO;
import com.eaio.iam.api.dto.UserOrgDTO;
import com.eaio.portal.api.PortalErrorCode;
import com.eaio.portal.api.dto.ProfileBriefDTO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class ProfileService {

    private final UserApi userApi;
    private final OrgApi orgApi;
    private final AuthnApi authnApi;

    public ProfileService(UserApi userApi, OrgApi orgApi, AuthnApi authnApi) {
        this.userApi = userApi;
        this.orgApi = orgApi;
        this.authnApi = authnApi;
    }

    public ProfileBriefDTO get(long userId) {
        UserDTO user = userApi.get(userId).orElseThrow(() -> new BusinessException(ErrorCode.DATA_NOT_FOUND));
        UserOrgDTO primary = user.orgs() == null ? null : user.orgs().stream()
                .filter(org -> Boolean.TRUE.equals(org.primaryOrg()))
                .findFirst()
                .orElse(null);
        Long orgId = primary == null ? null : primary.orgId();
        String orgName = null;
        if (primary != null) {
            orgName = primary.orgName();
            if (orgId != null) {
                try {
                    orgName = orgApi.get(orgId).map(OrgNodeDTO::name)
                            .filter(name -> name != null && !name.isBlank())
                            .orElse(primary.orgName());
                } catch (RuntimeException ignored) {
                    orgName = primary.orgName();
                }
            }
        }
        return new ProfileBriefDTO(user.id(), user.username(), user.nickname(), user.email(),
                user.mobile(), orgId, orgName, user.lastLoginAt());
    }

    public void changePassword(long userId, String oldPassword, String newPassword) {
        authnApi.changePassword(userId, oldPassword, newPassword);
    }

    public void update(long userId, Map<String, Object> body) {
        throw new BusinessException(PortalErrorCode.PROFILE_UPDATE_UNSUPPORTED);
    }
}
