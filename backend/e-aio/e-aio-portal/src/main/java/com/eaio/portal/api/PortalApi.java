package com.eaio.portal.api;

import java.util.List;

import com.eaio.portal.api.dto.PreferenceDTO;
import com.eaio.portal.api.dto.PreferenceSaveCmd;
import com.eaio.portal.api.dto.QuickEntryDTO;
import com.eaio.portal.api.dto.QuickEntrySaveCmd;
import com.eaio.portal.api.dto.WorkbenchDTO;

public interface PortalApi {

    WorkbenchDTO getWorkbench();

    List<QuickEntryDTO> getQuickEntries();

    void saveQuickEntries(List<QuickEntrySaveCmd> entries);

    PreferenceDTO getPreferences();

    void savePreferences(PreferenceSaveCmd cmd);
}
