package com.eaio.workflow.application.form;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.api.dto.FormDataDTO;
import com.eaio.workflow.api.dto.FormFieldError;
import com.eaio.workflow.api.dto.FormValidationResult;
import com.eaio.workflow.domain.definition.ProcessFormBinding;
import com.eaio.workflow.domain.form.FormData;
import com.eaio.workflow.domain.form.FormTemplate;
import com.eaio.workflow.infrastructure.persistence.mapper.FormDataMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.FormTemplateMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessFormBindingMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class FormDataService {

    public record FormSubmission(
            Long templateId,
            Integer templateVersion,
            Map<String, Object> data,
            Map<String, Object> flattened) {
    }

    private final FormTemplateMapper templateMapper;
    private final FormDataMapper formDataMapper;
    private final ProcessFormBindingMapper bindingMapper;
    private final FormValidator validator;
    private final IdGenerator idGenerator;

    public FormDataService(FormTemplateMapper templateMapper, FormDataMapper formDataMapper,
            ProcessFormBindingMapper bindingMapper, FormValidator validator, IdGenerator idGenerator) {
        this.templateMapper = templateMapper;
        this.formDataMapper = formDataMapper;
        this.bindingMapper = bindingMapper;
        this.validator = validator;
        this.idGenerator = idGenerator;
    }

    public FormSubmission prepare(Long definitionId, String nodeKey, Map<String, Object> formData,
            Map<String, Object> variables) {
        ProcessFormBinding binding = findBinding(definitionId, nodeKey);
        if (binding == null) {
            return null;
        }
        FormTemplate template = templateMapper.selectById(binding.getFormTemplateId());
        if (template == null) {
            throw new BusinessException(WorkflowErrorCode.WF_FORM_TEMPLATE_NOT_FOUND,
                    "绑定的表单模板不存在: " + binding.getFormTemplateId());
        }
        Map<String, Object> schema = JsonUtils.toMap(template.getSchemaJson());
        Map<String, Object> data = applyReadOnly(schema, formData, variables);
        FormValidationResult result = validator.validateData(schema, data);
        if (!result.valid()) {
            List<FormFieldError> errors = result.errors();
            String message = errors.isEmpty()
                    ? "表单数据校验失败"
                    : "表单数据校验失败: " + errors.get(0).field() + " " + errors.get(0).message();
            throw new BusinessException(WorkflowErrorCode.WF_FORM_DATA_INVALID, message, errors);
        }
        Map<String, Object> flattened = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : data.entrySet()) {
            if (entry.getKey() != null && !entry.getKey().isBlank()
                    && !(entry.getValue() instanceof Map<?, ?>)) {
                flattened.put(entry.getKey(), entry.getValue());
            }
        }
        return new FormSubmission(template.getId(), template.getFormVersion(), data, flattened);
    }

    public boolean hasBinding(Long definitionId, String nodeKey) {
        return findBinding(definitionId, nodeKey) != null;
    }

    public void mergeVariables(Map<String, Object> variables, FormSubmission submission) {
        if (submission == null) {
            return;
        }
        for (Map.Entry<String, Object> entry : submission.flattened().entrySet()) {
            String key = entry.getKey();
            if (variables.containsKey(key) && typeChanged(variables.get(key), entry.getValue())) {
                throw new BusinessException(WorkflowErrorCode.WF_VARIABLE_INVALID,
                        "表单字段类型与流程变量不一致: " + key);
            }
        }
        variables.putAll(submission.flattened());
    }

    public void save(Long instanceId, String nodeKey, FormSubmission submission, Long userId, Instant now) {
        if (submission == null) {
            return;
        }
        String dataJson = JsonUtils.toJson(submission.data());
        FormData existing = findFormData(instanceId, nodeKey);
        if (existing != null) {
            existing.setDataJson(dataJson);
            existing.setUpdatedAt(now);
            existing.setUpdatedBy(userId);
            formDataMapper.updateById(existing);
            return;
        }
        FormData formData = new FormData();
        formData.setId(idGenerator.nextId());
        formData.setInstanceId(instanceId);
        formData.setNodeKey(nodeKey);
        formData.setFormTemplateId(submission.templateId());
        formData.setFormVersion(submission.templateVersion());
        formData.setDataJson(dataJson);
        formData.setCreatedAt(now);
        formData.setCreatedBy(userId);
        formData.setUpdatedAt(now);
        formData.setUpdatedBy(userId);
        formData.setVersion(0);
        formData.setDeleted(false);
        try {
            formDataMapper.insert(formData);
        } catch (DuplicateKeyException ex) {
            FormData concurrent = findFormData(instanceId, nodeKey);
            if (concurrent == null) {
                throw ex;
            }
            concurrent.setDataJson(dataJson);
            concurrent.setUpdatedAt(now);
            concurrent.setUpdatedBy(userId);
            formDataMapper.updateById(concurrent);
        }
    }

    public FormDataDTO getData(Long instanceId, String nodeKey) {
        FormData formData = findFormData(instanceId, nodeKey);
        if (formData == null) {
            return null;
        }
        Map<String, Object> data = formData.getDataJson() == null || formData.getDataJson().isBlank()
                ? Map.of() : JsonUtils.toMap(formData.getDataJson());
        return new FormDataDTO(formData.getId(), formData.getInstanceId(), formData.getNodeKey(),
                formData.getFormTemplateId(), formData.getFormVersion(), data);
    }

    private FormData findFormData(Long instanceId, String nodeKey) {
        return formDataMapper.selectOne(new LambdaQueryWrapper<FormData>()
                .eq(FormData::getInstanceId, instanceId)
                .eq(FormData::getNodeKey, nodeKey)
                .last("LIMIT 1"));
    }

    private ProcessFormBinding findBinding(Long definitionId, String nodeKey) {
        return bindingMapper.selectOne(new LambdaQueryWrapper<ProcessFormBinding>()
                .eq(ProcessFormBinding::getDefinitionId, definitionId)
                .eq(ProcessFormBinding::getNodeKey, nodeKey)
                .last("LIMIT 1"));
    }

    private Map<String, Object> applyReadOnly(Map<String, Object> schema, Map<String, Object> formData,
            Map<String, Object> variables) {
        Map<String, Object> data = new LinkedHashMap<>();
        if (formData != null) {
            data.putAll(formData);
        }
        if (schema == null || !(schema.get("properties") instanceof Map<?, ?> properties)) {
            return data;
        }
        for (Map.Entry<?, ?> entry : properties.entrySet()) {
            String field = String.valueOf(entry.getKey());
            if (entry.getValue() instanceof Map<?, ?> property
                    && Boolean.TRUE.equals(property.get("readOnly"))) {
                if (variables != null && variables.containsKey(field)) {
                    data.put(field, variables.get(field));
                } else {
                    data.remove(field);
                }
            }
        }
        return data;
    }

    private boolean typeChanged(Object oldValue, Object newValue) {
        if (oldValue == null || newValue == null) {
            return false;
        }
        if (oldValue instanceof Number && newValue instanceof Number) {
            return false;
        }
        if (oldValue instanceof List<?> && newValue instanceof List<?>) {
            return false;
        }
        return !oldValue.getClass().equals(newValue.getClass());
    }
}
