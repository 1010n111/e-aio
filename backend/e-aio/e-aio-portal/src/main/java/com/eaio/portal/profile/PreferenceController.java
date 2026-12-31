package com.eaio.portal.profile;

import com.eaio.common.api.Result;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.portal.api.dto.PreferenceDTO;
import com.eaio.portal.api.dto.PreferenceSaveCmd;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/portal/preference")
@ConditionalOnProperty(name = "spring.datasource.url")
public class PreferenceController {

    private final PreferenceService preferenceService;
    private final TenantCtxProvider tenantCtx;

    public PreferenceController(PreferenceService preferenceService, TenantCtxProvider tenantCtx) {
        this.preferenceService = preferenceService;
        this.tenantCtx = tenantCtx;
    }

    @PostMapping("/Get")
    @PreAuthorize("isAuthenticated()")
    public Result<PreferenceDTO> get() {
        return Result.ok(new PreferenceDTO(preferenceService.get(tenantCtx.require().userId())));
    }

    @PostMapping("/Save")
    @PreAuthorize("isAuthenticated()")
    public Result<Void> save(@Valid @RequestBody PreferenceSaveCmd cmd) {
        preferenceService.save(tenantCtx.require().userId(), cmd.values());
        return Result.ok();
    }
}
