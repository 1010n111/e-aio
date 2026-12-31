package com.eaio.portal.web;

import java.util.List;

import com.eaio.portal.api.dto.QuickEntryDTO;
import com.eaio.portal.api.dto.QuickEntryIdCmd;
import com.eaio.portal.api.dto.QuickEntrySaveCmd;
import com.eaio.portal.api.dto.WorkbenchDTO;
import com.eaio.portal.application.PortalApiImpl;
import com.eaio.portal.application.QuickEntryService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnProperty(name = "spring.datasource.url")
public class PortalWorkbenchController {

    private final PortalApiImpl portalApi;
    private final QuickEntryService quickEntryService;

    public PortalWorkbenchController(PortalApiImpl portalApi, QuickEntryService quickEntryService) {
        this.portalApi = portalApi;
        this.quickEntryService = quickEntryService;
    }

    @PostMapping("/portal/workbench/Get")
    @PreAuthorize("isAuthenticated()")
    public WorkbenchDTO getWorkbench() {
        return portalApi.getWorkbench();
    }

    @PostMapping("/portal/quickEntry/GetList")
    @PreAuthorize("isAuthenticated()")
    public List<QuickEntryDTO> getQuickEntries() {
        return portalApi.getQuickEntries();
    }

    @PostMapping("/portal/quickEntry/Save")
    @PreAuthorize("hasAuthority('portal:quickEntry:manage')")
    public void saveQuickEntries(@RequestBody List<QuickEntrySaveCmd> entries) {
        portalApi.saveQuickEntries(entries);
    }

    @PostMapping("/portal/quickEntry/Delete")
    @PreAuthorize("hasAuthority('portal:quickEntry:manage')")
    public void deleteQuickEntry(@RequestBody QuickEntryIdCmd cmd) {
        quickEntryService.deleteQuickEntry(cmd == null ? null : cmd.id());
    }
}
