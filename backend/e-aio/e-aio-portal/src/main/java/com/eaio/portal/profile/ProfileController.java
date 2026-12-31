package com.eaio.portal.profile;

import java.util.Map;

import com.eaio.common.api.Result;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.ChangePasswordCmd;
import com.eaio.portal.api.dto.ProfileBriefDTO;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/portal/profile")
@ConditionalOnProperty(name = "spring.datasource.url")
public class ProfileController {

    private final ProfileService profileService;
    private final TenantCtxProvider tenantCtx;

    public ProfileController(ProfileService profileService, TenantCtxProvider tenantCtx) {
        this.profileService = profileService;
        this.tenantCtx = tenantCtx;
    }

    @PostMapping("/Get")
    @PreAuthorize("isAuthenticated()")
    public Result<ProfileBriefDTO> get() {
        return Result.ok(profileService.get(tenantCtx.require().userId()));
    }

    @PostMapping("/Update")
    @PreAuthorize("isAuthenticated()")
    public Result<Void> update(@RequestBody(required = false) Map<String, Object> body) {
        profileService.update(tenantCtx.require().userId(), body);
        return Result.ok();
    }

    @PostMapping("/ChangePassword")
    @PreAuthorize("isAuthenticated()")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordCmd cmd) {
        profileService.changePassword(tenantCtx.require().userId(), cmd.oldPassword(), cmd.newPassword());
        return Result.ok();
    }
}
