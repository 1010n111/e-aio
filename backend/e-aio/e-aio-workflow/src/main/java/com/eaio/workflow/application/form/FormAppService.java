package com.eaio.workflow.application.form;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditLog;
import com.eaio.audit.api.AuditMode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.workflow.api.FormApi;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.api.dto.FormDataDTO;
import com.eaio.workflow.api.dto.FormTemplateDTO;
import com.eaio.workflow.api.dto.FormTemplateQuery;
import com.eaio.workflow.api.dto.FormTemplateSaveCmd;
import com.eaio.workflow.api.dto.FormValidationResult;
import com.eaio.workflow.domain.form.FormTemplate;
import com.eaio.workflow.domain.definition.ProcessDefinition;
import com.eaio.workflow.domain.definition.ProcessFormBinding;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessDefinitionMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessFormBindingMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.FormTemplateMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class FormAppService implements FormApi {

    private static final String DRAFT = "DRAFT";
    private static final String PUBLISHED = "PUBLISHED";
    private static final String ARCHIVED = "ARCHIVED";
    private static final List<String> STATUSES = List.of(DRAFT, PUBLISHED, ARCHIVED);
    private static final int MAX_PAGE_SIZE = 200;

    private final FormTemplateMapper templateMapper;
    private final FormDataService formDataService;
    private final FormValidator validator;
    private final IdGenerator idGenerator;
    private final TenantCtxProvider tenantCtxProvider;
    private final ProcessFormBindingMapper bindingMapper;
    private final ProcessDefinitionMapper definitionMapper;

    public FormAppService(FormTemplateMapper templateMapper, FormDataService formDataService,
            FormValidator validator, IdGenerator idGenerator, TenantCtxProvider tenantCtxProvider,
            ProcessFormBindingMapper bindingMapper, ProcessDefinitionMapper definitionMapper) {
        this.templateMapper = templateMapper;
        this.formDataService = formDataService;
        this.validator = validator;
        this.idGenerator = idGenerator;
        this.tenantCtxProvider = tenantCtxProvider;
        this.bindingMapper = bindingMapper;
        this.definitionMapper = definitionMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public FormTemplateDTO getTemplate(long templateId) {
        return toDto(requireTemplate(templateId));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<FormTemplateDTO> getPage(FormTemplateQuery query) {
        FormTemplateQuery q = query == null ? new FormTemplateQuery(null, null, null, 1, 10) : query;
        int pageNum = q.pageNum() <= 0 ? 1 : q.pageNum();
        int pageSize = q.pageSize() <= 0 ? 10 : Math.min(q.pageSize(), MAX_PAGE_SIZE);
        LambdaQueryWrapper<FormTemplate> wrapper = new LambdaQueryWrapper<>();
        if (q.formKey() != null && !q.formKey().isBlank()) {
            wrapper.eq(FormTemplate::getFormKey, q.formKey().trim());
        }
        if (q.status() != null && !q.status().isBlank()) {
            String status = q.status().trim();
            if (!STATUSES.contains(status)) {
                throw new BusinessException(WorkflowErrorCode.WF_FORM_TEMPLATE_STATUS_INVALID,
                        "表单模板状态非法: " + status);
            }
            wrapper.eq(FormTemplate::getStatus, status);
        }
        if (q.keyword() != null && !q.keyword().isBlank()) {
            String keyword = q.keyword().trim();
            wrapper.and(w -> w.like(FormTemplate::getFormKey, keyword).or().like(FormTemplate::getName, keyword));
        }
        wrapper.orderByDesc(FormTemplate::getCreatedAt).orderByDesc(FormTemplate::getId);
        Page<FormTemplate> page = templateMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<FormTemplateDTO> records = page.getRecords().stream().map(this::toDto).toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.CREATE, objectType = "form_template",
            objectId = "#cmd.id()", actionExpression = "#cmd.id() == null ? 'CREATE' : 'UPDATE'",
            objectIdAfter = "#result.id()", summary = "'保存表单模板 ' + #cmd.formKey()")
    public FormTemplateDTO save(FormTemplateSaveCmd cmd) {
        String formKey = cmd.formKey().trim();
        String name = cmd.name().trim();
        validator.validateSchema(cmd.schemaJson());
        validator.validateUiSchema(cmd.uiSchemaJson());
        String schemaJson = JsonUtils.toJson(cmd.schemaJson());
        String uiSchemaJson = cmd.uiSchemaJson() == null ? null : JsonUtils.toJson(cmd.uiSchemaJson());
        long operatorId = tenantCtxProvider.require().userId();
        Instant now = Instant.now();
        FormTemplate template;
        if (cmd.id() == null) {
            template = new FormTemplate();
            template.setId(idGenerator.nextId());
            template.setFormKey(formKey);
            template.setName(name);
            template.setFormVersion(nextVersion(formKey));
            template.setStatus(DRAFT);
            template.setSchemaJson(schemaJson);
            template.setUiSchemaJson(uiSchemaJson);
            template.setDescription(cmd.description());
            template.setCreatedAt(now);
            template.setCreatedBy(operatorId);
            template.setUpdatedAt(now);
            template.setUpdatedBy(operatorId);
            template.setVersion(0);
            template.setDeleted(false);
            try {
                templateMapper.insert(template);
            } catch (DuplicateKeyException ex) {
                throw new BusinessException(WorkflowErrorCode.WF_FORM_TEMPLATE_STATUS_INVALID,
                        "表单模板版本并发冲突: " + formKey + " v" + template.getFormVersion());
            }
        } else {
            template = requireTemplate(cmd.id());
            if (!DRAFT.equals(template.getStatus())) {
                throw new BusinessException(WorkflowErrorCode.WF_FORM_TEMPLATE_STATUS_INVALID,
                        "仅草稿状态的表单模板可以修改: " + template.getStatus());
            }
            if (!template.getFormKey().equals(formKey)) {
                throw new BusinessException(WorkflowErrorCode.WF_FORM_SCHEMA_INVALID,
                        "草稿不允许修改 formKey");
            }
            template.setName(name);
            template.setSchemaJson(schemaJson);
            template.setUiSchemaJson(uiSchemaJson);
            template.setDescription(cmd.description());
            template.setUpdatedAt(now);
            template.setUpdatedBy(operatorId);
            if (templateMapper.updateById(template) != 1) {
                throw new BusinessException(WorkflowErrorCode.WF_FORM_TEMPLATE_STATUS_INVALID,
                        "表单模板已被并发修改: " + template.getId());
            }
        }
        return toDto(template);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "form_template",
            objectId = "#templateId", summary = "'发布表单模板 ' + #templateId", mode = AuditMode.STRONG)
    public FormTemplateDTO publish(long templateId) {
        FormTemplate template = requireTemplate(templateId);
        if (!DRAFT.equals(template.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_FORM_TEMPLATE_STATUS_INVALID,
                    "仅草稿状态的表单模板可以发布: " + template.getStatus());
        }
        Map<String, Object> schema = JsonUtils.toMap(template.getSchemaJson());
        validator.validateSchema(schema);
        Map<String, Object> uiSchema = template.getUiSchemaJson() == null || template.getUiSchemaJson().isBlank()
                ? null : JsonUtils.toMap(template.getUiSchemaJson());
        validator.validateUiSchema(uiSchema);
        Instant now = Instant.now();
        long operatorId = tenantCtxProvider.require().userId();
        template.setStatus(PUBLISHED);
        template.setPublishedAt(now);
        template.setPublishedBy(operatorId);
        template.setUpdatedAt(now);
        template.setUpdatedBy(operatorId);
        if (templateMapper.updateById(template) != 1) {
            throw new BusinessException(WorkflowErrorCode.WF_FORM_TEMPLATE_STATUS_INVALID,
                    "表单模板已被并发修改: " + template.getId());
        }
        return toDto(template);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.ARCHIVE, objectType = "form_template",
            objectId = "#templateId", summary = "'归档表单模板 ' + #templateId")
    public void archive(long templateId) {
        FormTemplate template = requireTemplate(templateId);
        if (!PUBLISHED.equals(template.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_FORM_TEMPLATE_STATUS_INVALID,
                    "仅已发布状态的表单模板可以归档: " + template.getStatus());
        }
        Instant now = Instant.now();
        long operatorId = tenantCtxProvider.require().userId();
        template.setStatus(ARCHIVED);
        template.setUpdatedAt(now);
        template.setUpdatedBy(operatorId);
        if (templateMapper.updateById(template) != 1) {
            throw new BusinessException(WorkflowErrorCode.WF_FORM_TEMPLATE_STATUS_INVALID,
                    "表单模板已被并发修改: " + template.getId());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public FormDataDTO getData(long instanceId, String nodeKey) {
        return formDataService.getData(instanceId, nodeKey);
    }

    @Override
    @Transactional(readOnly = true)
    public FormValidationResult validate(long templateId, Map<String, Object> data) {
        FormTemplate template = requireTemplate(templateId);
        Map<String, Object> schema = JsonUtils.toMap(template.getSchemaJson());
        return validator.validateData(schema, data == null ? Map.of() : data);
    }

    private FormTemplate requireTemplate(long templateId) {
        FormTemplate template = templateMapper.selectById(templateId);
        if (template == null) {
            throw new BusinessException(WorkflowErrorCode.WF_FORM_TEMPLATE_NOT_FOUND,
                    "表单模板不存在: " + templateId);
        }
        return template;
    }

    private int nextVersion(String formKey) {
        FormTemplate latest = templateMapper.selectOne(new LambdaQueryWrapper<FormTemplate>()
                .eq(FormTemplate::getFormKey, formKey)
                .orderByDesc(FormTemplate::getFormVersion)
                .last("LIMIT 1"));
        return latest == null || latest.getFormVersion() == null ? 1 : latest.getFormVersion() + 1;
    }

    private FormTemplateDTO toDto(FormTemplate template) {
        Map<String, Object> schema = template.getSchemaJson() == null || template.getSchemaJson().isBlank()
                ? Map.of() : JsonUtils.toMap(template.getSchemaJson());
        Map<String, Object> uiSchema = template.getUiSchemaJson() == null || template.getUiSchemaJson().isBlank()
                ? null : JsonUtils.toMap(template.getUiSchemaJson());
        return new FormTemplateDTO(template.getId(), template.getFormKey(), template.getName(),
                template.getFormVersion(), template.getStatus(), schema, uiSchema,
                template.getDescription(), template.getPublishedAt(), template.getVersion(),
                bindingsOf(template.getId()));
    }

    private List<String> bindingsOf(Long templateId) {
        if (templateId == null) {
            return List.of();
        }
        List<ProcessFormBinding> bindings = bindingMapper.selectList(
                new LambdaQueryWrapper<ProcessFormBinding>()
                        .eq(ProcessFormBinding::getFormTemplateId, templateId));
        if (bindings == null || bindings.isEmpty()) {
            return List.of();
        }
        List<Long> definitionIds = bindings.stream().map(ProcessFormBinding::getDefinitionId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        Map<Long, ProcessDefinition> definitions = new java.util.HashMap<>();
        if (!definitionIds.isEmpty()) {
            List<ProcessDefinition> loaded = definitionMapper.selectBatchIds(definitionIds);
            if (loaded != null) {
                for (ProcessDefinition definition : loaded) {
                    definitions.put(definition.getId(), definition);
                }
            }
        }
        return bindings.stream().map(binding -> {
            ProcessDefinition definition = definitions.get(binding.getDefinitionId());
            String target = definition == null
                    ? "definition#" + binding.getDefinitionId()
                    : definition.getDefKey() + " v" + definition.getDefVersion();
            return target + " / " + binding.getNodeKey();
        }).toList();
    }
}
