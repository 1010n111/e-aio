package com.eaio.workflow.application.definition;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditLog;
import com.eaio.audit.api.AuditMode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.exception.JsonException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.api.dto.DefinitionDiffDTO;
import com.eaio.workflow.api.dto.DefinitionDiffQuery;
import com.eaio.workflow.api.dto.DefinitionIdCmd;
import com.eaio.workflow.api.dto.DefinitionKeyCmd;
import com.eaio.workflow.api.dto.DefinitionQuery;
import com.eaio.workflow.api.dto.DefinitionSaveCmd;
import com.eaio.workflow.api.dto.DefinitionStateCmd;
import com.eaio.workflow.api.dto.ProcessDefinitionDTO;
import com.eaio.workflow.application.definition.BpmnValidator.ValidatedDefinition;
import com.eaio.workflow.application.definition.DefinitionDiffCalculator.DiffResult;
import com.eaio.workflow.domain.definition.ProcessCondition;
import com.eaio.workflow.domain.definition.ProcessDefinition;
import com.eaio.workflow.domain.definition.ProcessFormBinding;
import com.eaio.workflow.domain.definition.ProcessNode;
import com.eaio.workflow.domain.form.FormTemplate;
import com.eaio.workflow.infrastructure.persistence.mapper.FormTemplateMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessConditionMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessDefinitionMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessFormBindingMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessNodeMapper;
import org.flowable.common.engine.api.FlowableException;
import org.flowable.engine.ProcessEngine;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.repository.Deployment;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class DefinitionAppService {

    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String STATUS_SUSPENDED = "SUSPENDED";
    private static final String STATUS_ARCHIVED = "ARCHIVED";
    private static final List<String> CATEGORIES = List.of("GENERIC", "APPROVAL");

    private final ProcessDefinitionMapper definitionMapper;
    private final ProcessNodeMapper nodeMapper;
    private final ProcessConditionMapper conditionMapper;
    private final ProcessFormBindingMapper bindingMapper;
    private final FormTemplateMapper formTemplateMapper;
    private final BpmnValidator bpmnValidator;
    private final IdGenerator idGenerator;
    private final TenantCtxProvider tenantCtxProvider;
    private final ObjectProvider<ProcessEngine> processEngineProvider;

    public DefinitionAppService(ProcessDefinitionMapper definitionMapper, ProcessNodeMapper nodeMapper,
            ProcessConditionMapper conditionMapper, ProcessFormBindingMapper bindingMapper,
            FormTemplateMapper formTemplateMapper, BpmnValidator bpmnValidator, IdGenerator idGenerator,
            TenantCtxProvider tenantCtxProvider, ObjectProvider<ProcessEngine> processEngineProvider) {
        this.definitionMapper = definitionMapper;
        this.nodeMapper = nodeMapper;
        this.conditionMapper = conditionMapper;
        this.bindingMapper = bindingMapper;
        this.formTemplateMapper = formTemplateMapper;
        this.bpmnValidator = bpmnValidator;
        this.idGenerator = idGenerator;
        this.tenantCtxProvider = tenantCtxProvider;
        this.processEngineProvider = processEngineProvider;
    }

    public PageResult<ProcessDefinitionDTO> page(DefinitionQuery query) {
        int pageNum = query == null || query.pageNum() <= 0 ? 1 : query.pageNum();
        int pageSize = query == null || query.pageSize() <= 0 ? 10 : query.pageSize();
        LambdaQueryWrapper<ProcessDefinition> wrapper = new LambdaQueryWrapper<>();
        if (query != null) {
            if (query.defKey() != null && !query.defKey().isBlank()) {
                wrapper.like(ProcessDefinition::getDefKey, query.defKey().trim());
            }
            if (query.category() != null && !query.category().isBlank()) {
                wrapper.eq(ProcessDefinition::getCategory, query.category().trim());
            }
            if (query.status() != null && !query.status().isBlank()) {
                wrapper.eq(ProcessDefinition::getStatus, query.status().trim());
            }
            if (query.keyword() != null && !query.keyword().isBlank()) {
                String keyword = query.keyword().trim();
                wrapper.and(w -> w.like(ProcessDefinition::getName, keyword)
                        .or().like(ProcessDefinition::getDefKey, keyword));
            }
        }
        wrapper.orderByAsc(ProcessDefinition::getDefKey)
                .orderByDesc(ProcessDefinition::getDefVersion)
                .orderByDesc(ProcessDefinition::getId);
        Page<ProcessDefinition> page = definitionMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<ProcessDefinitionDTO> records = page.getRecords().stream()
                .map(def -> toDto(def, false)).toList();
        return PageResult.from(page.getCurrent(), page.getSize(), page.getTotal(), records);
    }

    public ProcessDefinitionDTO get(DefinitionIdCmd cmd) {
        return toDto(requireDefinition(cmd.id()), true);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.CREATE, objectType = "workflow_definition",
            objectId = "#cmd.id()", actionExpression = "#cmd.id() == null ? 'CREATE' : 'UPDATE'",
            objectIdAfter = "#result.id()", summary = "'保存流程定义 ' + #cmd.name()")
    public ProcessDefinitionDTO save(DefinitionSaveCmd cmd) {
        String defKey = cmd.defKey().trim();
        String category = cmd.category() == null || cmd.category().isBlank()
                ? null : cmd.category().trim();
        if (category != null && !CATEGORIES.contains(category)) {
            throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_VALIDATION_FAILED,
                    "category 必须是 GENERIC 或 APPROVAL: " + category);
        }
        String variableSchema = cmd.variableSchema() == null ? "{}" : JsonUtils.toJson(cmd.variableSchema());
        long operatorId = currentUserId();
        Instant now = Instant.now();
        ProcessDefinition definition;
        if (cmd.id() == null) {
            definition = new ProcessDefinition();
            definition.setId(idGenerator.nextId());
            definition.setDefKey(defKey);
            definition.setName(cmd.name().trim());
            definition.setCategory(category == null ? "GENERIC" : category);
            definition.setDefVersion(nextVersion(defKey));
            definition.setStatus(STATUS_DRAFT);
            definition.setBpmnXml(cmd.bpmnXml());
            definition.setVariableSchema(variableSchema);
            definition.setBizResourceCode(cmd.bizResourceCode());
            definition.setDescription(cmd.description());
            definition.setCreatedAt(now);
            definition.setCreatedBy(operatorId);
            definition.setUpdatedAt(now);
            definition.setUpdatedBy(operatorId);
            definition.setVersion(0);
            definition.setDeleted(false);
            try {
                definitionMapper.insert(definition);
            } catch (DuplicateKeyException e) {
                throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_VERSION_CONFLICT,
                        "流程定义版本并发冲突: " + defKey + " v" + definition.getDefVersion());
            }
        } else {
            definition = requireDefinition(cmd.id());
            if (!STATUS_DRAFT.equals(definition.getStatus())) {
                throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_STATUS_INVALID,
                        "仅草稿状态的流程定义可以修改: " + definition.getStatus());
            }
            if (!definition.getDefKey().equals(defKey)) {
                throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_VALIDATION_FAILED,
                        "草稿不允许修改 defKey");
            }
            if (category != null) {
                definition.setCategory(category);
            }
            definition.setName(cmd.name().trim());
            definition.setBpmnXml(cmd.bpmnXml());
            definition.setVariableSchema(variableSchema);
            definition.setBizResourceCode(cmd.bizResourceCode());
            definition.setDescription(cmd.description());
            definition.setUpdatedAt(now);
            definition.setUpdatedBy(operatorId);
            try {
                if (definitionMapper.updateById(definition) != 1) {
                    throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_VERSION_CONFLICT,
                            "流程定义已被并发修改: " + definition.getId());
                }
            } catch (DuplicateKeyException e) {
                throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_VERSION_CONFLICT,
                        "流程定义版本并发冲突: " + defKey);
            }
        }
        return toDto(definition, true);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.CREATE, objectType = "workflow_definition",
            objectId = "#cmd.id()", objectIdAfter = "#result.id()", summary = "'复制流程定义 ' + #cmd.id()")
    public ProcessDefinitionDTO copy(DefinitionIdCmd cmd) {
        ProcessDefinition source = requireDefinition(cmd.id());
        ProcessDefinition copy = new ProcessDefinition();
        copy.setId(idGenerator.nextId());
        copy.setDefKey(source.getDefKey());
        copy.setName(source.getName());
        copy.setCategory(source.getCategory());
        copy.setDefVersion(nextVersion(source.getDefKey()));
        copy.setStatus(STATUS_DRAFT);
        copy.setBpmnXml(source.getBpmnXml());
        copy.setVariableSchema(source.getVariableSchema() == null ? "{}" : source.getVariableSchema());
        copy.setBizResourceCode(source.getBizResourceCode());
        copy.setDescription(source.getDescription());
        long operatorId = currentUserId();
        Instant now = Instant.now();
        copy.setCreatedAt(now);
        copy.setCreatedBy(operatorId);
        copy.setUpdatedAt(now);
        copy.setUpdatedBy(operatorId);
        copy.setVersion(0);
        copy.setDeleted(false);
        try {
            definitionMapper.insert(copy);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_VERSION_CONFLICT,
                    "流程定义版本并发冲突: " + copy.getDefKey() + " v" + copy.getDefVersion());
        }
        return toDto(copy, true);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "workflow_definition",
            objectId = "#cmd.id()", summary = "'发布流程定义 ' + #cmd.id()",
            mode = AuditMode.STRONG)
    public ProcessDefinitionDTO publish(DefinitionIdCmd cmd) {
        ProcessDefinition definition = requireDefinition(cmd.id());
        if (!STATUS_DRAFT.equals(definition.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_STATUS_INVALID,
                    "仅草稿状态的流程定义可以发布: " + definition.getStatus());
        }
        ValidatedDefinition validated = bpmnValidator.validate(definition.getBpmnXml(),
                parseSchema(definition.getVariableSchema()));
        Map<String, Long> templateIds = resolveFormTemplates(validated.formTemplateKeys());
        long operatorId = currentUserId();
        Instant now = Instant.now();

        long definitionId = definition.getId();
        nodeMapper.delete(new LambdaQueryWrapper<ProcessNode>().eq(ProcessNode::getDefinitionId, definitionId));
        conditionMapper.delete(
                new LambdaQueryWrapper<ProcessCondition>().eq(ProcessCondition::getDefinitionId, definitionId));
        bindingMapper.delete(
                new LambdaQueryWrapper<ProcessFormBinding>().eq(ProcessFormBinding::getDefinitionId, definitionId));

        for (ProcessNode node : validated.nodes()) {
            node.setId(idGenerator.nextId());
            node.setDefinitionId(definitionId);
            if (validated.formTemplateKeys().containsKey(node.getNodeKey())) {
                node.setFormTemplateId(templateIds.get(node.getNodeKey()));
            }
            node.setCreatedAt(now);
            nodeMapper.insert(node);
        }
        for (ProcessCondition condition : validated.conditions()) {
            condition.setId(idGenerator.nextId());
            condition.setDefinitionId(definitionId);
            condition.setCreatedAt(now);
            conditionMapper.insert(condition);
        }
        for (Map.Entry<String, String> entry : validated.formTemplateKeys().entrySet()) {
            ProcessFormBinding binding = new ProcessFormBinding();
            binding.setId(idGenerator.nextId());
            binding.setDefinitionId(definitionId);
            binding.setNodeKey(entry.getKey());
            binding.setFormTemplateId(templateIds.get(entry.getKey()));
            binding.setCreatedAt(now);
            bindingMapper.insert(binding);
        }

        String flowableDefId = deploy(definition, validated.deployXml());
        definition.setStatus(STATUS_PUBLISHED);
        definition.setFlowableDefId(flowableDefId);
        definition.setPublishedAt(now);
        definition.setPublishedBy(operatorId);
        definition.setUpdatedAt(now);
        definition.setUpdatedBy(operatorId);
        if (definitionMapper.updateById(definition) != 1) {
            throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_VERSION_CONFLICT,
                    "流程定义已被并发修改: " + definition.getId());
        }
        return toDto(definition, true);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "workflow_definition",
            objectId = "#cmd.id()", summary = "'停用流程定义 ' + #cmd.id()")
    public ProcessDefinitionDTO suspend(DefinitionStateCmd cmd) {
        ProcessDefinition definition = requireDefinition(cmd.id());
        if (!STATUS_PUBLISHED.equals(definition.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_STATUS_INVALID,
                    "仅已发布状态的流程定义可以停用: " + definition.getStatus());
        }
        updateStatus(definition, STATUS_SUSPENDED);
        return toDto(definition, true);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "workflow_definition",
            objectId = "#cmd.id()", summary = "'启用流程定义 ' + #cmd.id()")
    public ProcessDefinitionDTO resume(DefinitionStateCmd cmd) {
        ProcessDefinition definition = requireDefinition(cmd.id());
        if (!STATUS_SUSPENDED.equals(definition.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_STATUS_INVALID,
                    "仅停用状态的流程定义可以启用: " + definition.getStatus());
        }
        updateStatus(definition, STATUS_PUBLISHED);
        return toDto(definition, true);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.ARCHIVE, objectType = "workflow_definition",
            objectId = "#cmd.id()", summary = "'归档流程定义 ' + #cmd.id()")
    public ProcessDefinitionDTO archive(DefinitionStateCmd cmd) {
        ProcessDefinition definition = requireDefinition(cmd.id());
        if (!STATUS_PUBLISHED.equals(definition.getStatus())
                && !STATUS_SUSPENDED.equals(definition.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_STATUS_INVALID,
                    "仅已发布或已停用状态的流程定义可以归档: " + definition.getStatus());
        }
        updateStatus(definition, STATUS_ARCHIVED);
        return toDto(definition, true);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "workflow", action = AuditAction.DELETE, objectType = "workflow_definition",
            objectId = "#cmd.id()", summary = "'删除流程定义 ' + #cmd.id()")
    public void delete(DefinitionIdCmd cmd) {
        ProcessDefinition definition = requireDefinition(cmd.id());
        if (!STATUS_DRAFT.equals(definition.getStatus())) {
            throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_STATUS_INVALID,
                    "仅草稿状态的流程定义可以删除: " + definition.getStatus());
        }
        definitionMapper.deleteById(definition);
    }

    public List<ProcessDefinitionDTO> getVersions(DefinitionKeyCmd cmd) {
        List<ProcessDefinition> definitions = definitionMapper.selectList(
                new LambdaQueryWrapper<ProcessDefinition>()
                        .eq(ProcessDefinition::getDefKey, cmd.defKey().trim())
                        .orderByDesc(ProcessDefinition::getDefVersion));
        return definitions.stream().map(def -> toDto(def, false)).toList();
    }

    public DefinitionDiffDTO diff(DefinitionDiffQuery query) {
        ProcessDefinition from = requireDefinition(query.fromId());
        ProcessDefinition to = requireDefinition(query.toId());
        Projection fromProjection = loadProjection(from);
        Projection toProjection = loadProjection(to);
        DiffResult diff = DefinitionDiffCalculator.diff(
                fromProjection.nodes(), toProjection.nodes(),
                fromProjection.conditions(), toProjection.conditions(),
                fromProjection.bindings(), toProjection.bindings());
        return new DefinitionDiffDTO(toDto(from, true), toDto(to, true),
                diff.addedNodes(), diff.removedNodes(), diff.changedNodes(), diff.changedBindings());
    }

    private void updateStatus(ProcessDefinition definition, String status) {
        definition.setStatus(status);
        definition.setUpdatedAt(Instant.now());
        definition.setUpdatedBy(currentUserId());
        if (definitionMapper.updateById(definition) != 1) {
            throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_VERSION_CONFLICT,
                    "流程定义已被并发修改: " + definition.getId());
        }
    }

    private ProcessDefinition requireDefinition(Long id) {
        ProcessDefinition definition = id == null ? null : definitionMapper.selectById(id);
        if (definition == null) {
            throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_NOT_FOUND,
                    "流程定义不存在: " + id);
        }
        return definition;
    }

    private int nextVersion(String defKey) {
        return definitionMapper.maxVersion(defKey) + 1;
    }

    private Map<String, Object> parseSchema(String schemaJson) {
        if (schemaJson == null || schemaJson.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> schema = JsonUtils.toMap(schemaJson);
            return schema == null ? Map.of() : schema;
        } catch (JsonException e) {
            throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_VALIDATION_FAILED,
                    "variableSchema 不是合法 JSON 对象");
        }
    }

    private Map<String, Long> resolveFormTemplates(Map<String, String> formTemplateKeys) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : formTemplateKeys.entrySet()) {
            String formKey = entry.getValue();
            List<FormTemplate> templates = formTemplateMapper.selectList(
                    new LambdaQueryWrapper<FormTemplate>()
                            .eq(FormTemplate::getFormKey, formKey)
                            .orderByDesc(FormTemplate::getFormVersion));
            Optional<FormTemplate> published = templates.stream()
                    .filter(t -> STATUS_PUBLISHED.equals(t.getStatus()))
                    .findFirst();
            if (published.isEmpty()) {
                if (templates.isEmpty()) {
                    throw new BusinessException(WorkflowErrorCode.WF_FORM_TEMPLATE_NOT_FOUND,
                            "表单模板不存在: " + formKey + "（节点 " + entry.getKey() + "）");
                }
                throw new BusinessException(WorkflowErrorCode.WF_FORM_TEMPLATE_STATUS_INVALID,
                        "表单模板未发布: " + formKey + "（节点 " + entry.getKey() + "）");
            }
            result.put(entry.getKey(), published.get().getId());
        }
        return result;
    }

    private String deploy(ProcessDefinition definition, String deployXml) {
        ProcessEngine engine = processEngineProvider.getIfAvailable();
        if (engine == null) {
            throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR, "流程引擎未启用");
        }
        try {
            RepositoryService repositoryService = engine.getRepositoryService();
            Deployment deployment = repositoryService.createDeployment()
                    .name(definition.getDefKey() + ":" + definition.getDefVersion())
                    .addString(definition.getDefKey() + ".bpmn20.xml", deployXml)
                    .deploy();
            return deployment.getId();
        } catch (FlowableException e) {
            throw new BusinessException(WorkflowErrorCode.WF_FLOWABLE_ERROR,
                    "流程部署失败: " + e.getMessage());
        }
    }

    private Projection loadProjection(ProcessDefinition definition) {
        List<ProcessNode> nodes = nodeMapper.selectList(
                new LambdaQueryWrapper<ProcessNode>().eq(ProcessNode::getDefinitionId, definition.getId()));
        if (!nodes.isEmpty()) {
            List<ProcessCondition> conditions = conditionMapper.selectList(
                    new LambdaQueryWrapper<ProcessCondition>()
                            .eq(ProcessCondition::getDefinitionId, definition.getId()));
            List<ProcessFormBinding> bindings = bindingMapper.selectList(
                    new LambdaQueryWrapper<ProcessFormBinding>()
                            .eq(ProcessFormBinding::getDefinitionId, definition.getId()));
            return new Projection(nodes, conditions, bindings);
        }
        ValidatedDefinition validated = bpmnValidator.validate(definition.getBpmnXml(),
                parseSchema(definition.getVariableSchema()));
        Map<String, Long> templateIds = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : validated.formTemplateKeys().entrySet()) {
            List<FormTemplate> templates = formTemplateMapper.selectList(
                    new LambdaQueryWrapper<FormTemplate>()
                            .eq(FormTemplate::getFormKey, entry.getValue())
                            .eq(FormTemplate::getStatus, STATUS_PUBLISHED)
                            .orderByDesc(FormTemplate::getFormVersion));
            templateIds.put(entry.getKey(), templates.isEmpty() ? null : templates.get(0).getId());
        }
        List<ProcessFormBinding> bindings = new ArrayList<>();
        for (ProcessNode node : validated.nodes()) {
            if (validated.formTemplateKeys().containsKey(node.getNodeKey())) {
                node.setFormTemplateId(templateIds.get(node.getNodeKey()));
                ProcessFormBinding binding = new ProcessFormBinding();
                binding.setNodeKey(node.getNodeKey());
                binding.setFormTemplateId(templateIds.get(node.getNodeKey()));
                bindings.add(binding);
            }
        }
        return new Projection(validated.nodes(), validated.conditions(), bindings);
    }

    private record Projection(List<ProcessNode> nodes, List<ProcessCondition> conditions,
            List<ProcessFormBinding> bindings) {
    }

    private ProcessDefinitionDTO toDto(ProcessDefinition definition, boolean includeXml) {
        Map<String, Object> schema;
        try {
            schema = definition.getVariableSchema() == null || definition.getVariableSchema().isBlank()
                    ? Map.of() : JsonUtils.toMap(definition.getVariableSchema());
        } catch (JsonException e) {
            schema = Map.of();
        }
        if (schema == null) {
            schema = Map.of();
        }
        return new ProcessDefinitionDTO(
                definition.getId(),
                definition.getDefKey(),
                definition.getName(),
                definition.getCategory(),
                definition.getDefVersion(),
                definition.getStatus(),
                definition.getFlowableDefId(),
                includeXml ? definition.getBpmnXml() : null,
                schema,
                definition.getBizResourceCode(),
                definition.getDescription(),
                definition.getPublishedAt(),
                definition.getPublishedBy(),
                definition.getVersion(),
                definition.getCreatedAt(),
                definition.getUpdatedAt());
    }

    private long currentUserId() {
        return tenantCtxProvider.current().map(TenantContext::userId).orElse(0L);
    }
}
