package com.eaio.workflow.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.workflow.api.dto.DefinitionIdCmd;
import com.eaio.workflow.api.dto.FormDataDTO;
import com.eaio.workflow.api.dto.FormDataQuery;
import com.eaio.workflow.api.dto.FormTemplateDTO;
import com.eaio.workflow.api.dto.FormTemplateQuery;
import com.eaio.workflow.api.dto.FormTemplateSaveCmd;
import com.eaio.workflow.api.dto.FormValidateCmd;
import com.eaio.workflow.api.dto.FormValidationResult;
import com.eaio.workflow.application.form.FormAppService;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/workflow/form")
@ConditionalOnProperty(name = "spring.datasource.url")
public class FormController {

    private final FormAppService service;

    public FormController(FormAppService service) {
        this.service = service;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('workflow:form:list')")
    public PageResult<FormTemplateDTO> getPage(@RequestBody(required = false) FormTemplateQuery query) {
        return service.getPage(query);
    }

    @PostMapping("/Get")
    @PreAuthorize("hasAuthority('workflow:form:query')")
    public FormTemplateDTO get(@Valid @RequestBody DefinitionIdCmd cmd) {
        return service.getTemplate(cmd.id());
    }

    @PostMapping("/Save")
    @PreAuthorize("hasAuthority('workflow:form:save')")
    public FormTemplateDTO save(@Valid @RequestBody FormTemplateSaveCmd cmd) {
        return service.save(cmd);
    }

    @PostMapping("/Publish")
    @PreAuthorize("hasAuthority('workflow:form:publish')")
    public FormTemplateDTO publish(@Valid @RequestBody DefinitionIdCmd cmd) {
        return service.publish(cmd.id());
    }

    @PostMapping("/Archive")
    @PreAuthorize("hasAuthority('workflow:form:archive')")
    public void archive(@Valid @RequestBody DefinitionIdCmd cmd) {
        service.archive(cmd.id());
    }

    @PostMapping("/Validate")
    @PreAuthorize("hasAuthority('workflow:form:query')")
    public FormValidationResult validate(@Valid @RequestBody FormValidateCmd cmd) {
        return service.validate(cmd.templateId(), cmd.data());
    }

    @PostMapping("/GetData")
    @PreAuthorize("hasAuthority('workflow:instance:query')")
    public FormDataDTO getData(@Valid @RequestBody FormDataQuery query) {
        return service.getData(query.instanceId(), query.nodeKey());
    }
}
