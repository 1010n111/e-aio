package com.eaio.iam.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.iam.api.dto.ContactDTO;
import com.eaio.iam.api.dto.ContactQuery;
import com.eaio.iam.application.person.ContactServiceImpl;
import com.eaio.platform.api.ExcelApi;
import com.eaio.platform.api.dto.ExcelExportCmd;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/iam/contact")
@ConditionalOnProperty(name = "spring.datasource.url")
public class ContactController {

    private final ContactServiceImpl contactService;
    private final ExcelApi excelApi;

    public ContactController(ContactServiceImpl contactService, ExcelApi excelApi) {
        this.contactService = contactService;
        this.excelApi = excelApi;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('iam:contact:list')")
    public PageResult<ContactDTO> getPage(@RequestBody(required = false) ContactQuery query) {
        return contactService.getPage(query);
    }

    @PostMapping("/Export")
    @PreAuthorize("hasAuthority('iam:contact:export')")
    public Map<String, String> export(@RequestBody(required = false) ContactQuery query) {
        String json = query == null ? "{}" : "{\"keyword\":" + quote(query.keyword())
                + ",\"orgId\":" + query.orgId() + ",\"includeSubOrg\":" + query.includeSubOrg()
                + ",\"positionCode\":" + quote(query.positionCode()) + "}";
        String taskId = excelApi.export(new ExcelExportCmd("iam.contact.export", null, json));
        return Map.of("taskId", taskId);
    }

    private static String quote(String value) {
        if (value == null) {
            return "null";
        }
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r") + "\"";
    }
}
