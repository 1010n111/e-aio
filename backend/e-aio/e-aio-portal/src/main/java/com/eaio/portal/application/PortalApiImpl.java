package com.eaio.portal.application;

import java.util.List;

import com.eaio.portal.api.PortalApi;
import com.eaio.portal.api.dto.PreferenceDTO;
import com.eaio.portal.api.dto.PreferenceSaveCmd;
import com.eaio.portal.api.dto.QuickEntryDTO;
import com.eaio.portal.api.dto.QuickEntrySaveCmd;
import com.eaio.portal.api.dto.WorkbenchDTO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class PortalApiImpl implements PortalApi {

    private final WorkbenchAggregator workbenchAggregator;
    private final QuickEntryService quickEntryService;

    public PortalApiImpl(WorkbenchAggregator workbenchAggregator, QuickEntryService quickEntryService) {
        this.workbenchAggregator = workbenchAggregator;
        this.quickEntryService = quickEntryService;
    }

    @Override
    public WorkbenchDTO getWorkbench() {
        return workbenchAggregator.aggregate();
    }

    @Override
    public List<QuickEntryDTO> getQuickEntries() {
        return quickEntryService.getQuickEntries();
    }

    @Override
    public void saveQuickEntries(List<QuickEntrySaveCmd> entries) {
        quickEntryService.saveQuickEntries(entries);
    }

    @Override
    public PreferenceDTO getPreferences() {
        throw new UnsupportedOperationException("preferences not implemented");
    }

    @Override
    public void savePreferences(PreferenceSaveCmd cmd) {
        throw new UnsupportedOperationException("preferences not implemented");
    }
}
