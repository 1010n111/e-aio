package com.eaio.portal.application;

import java.util.List;

import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.portal.api.PortalApi;
import com.eaio.portal.api.dto.PreferenceDTO;
import com.eaio.portal.api.dto.PreferenceSaveCmd;
import com.eaio.portal.api.dto.QuickEntryDTO;
import com.eaio.portal.api.dto.QuickEntrySaveCmd;
import com.eaio.portal.api.dto.WorkbenchDTO;
import com.eaio.portal.profile.PreferenceService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class PortalApiImpl implements PortalApi {

    private final PreferenceService preferenceService;
    private final TenantCtxProvider tenantCtx;

    public PortalApiImpl(PreferenceService preferenceService, TenantCtxProvider tenantCtx) {
        this.preferenceService = preferenceService;
        this.tenantCtx = tenantCtx;
    }

    @Override
    public WorkbenchDTO getWorkbench() {
        throw new UnsupportedOperationException("workbench not implemented in T7");
    }

    @Override
    public List<QuickEntryDTO> getQuickEntries() {
        throw new UnsupportedOperationException("quickEntry not implemented in T7");
    }

    @Override
    public void saveQuickEntries(List<QuickEntrySaveCmd> entries) {
        throw new UnsupportedOperationException("quickEntry not implemented in T7");
    }

    @Override
    public PreferenceDTO getPreferences() {
        return new PreferenceDTO(preferenceService.get(tenantCtx.require().userId()));
    }

    @Override
    public void savePreferences(PreferenceSaveCmd cmd) {
        preferenceService.save(tenantCtx.require().userId(), cmd.values());
    }
}
