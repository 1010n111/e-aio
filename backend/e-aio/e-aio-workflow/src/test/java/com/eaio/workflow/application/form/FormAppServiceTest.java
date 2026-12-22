package com.eaio.workflow.application.form;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.audit.api.AuditLog;
import com.eaio.audit.api.AuditMode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.workflow.api.dto.FormTemplateDTO;
import com.eaio.workflow.api.dto.FormTemplateQuery;
import com.eaio.workflow.api.dto.FormTemplateSaveCmd;
import com.eaio.workflow.api.dto.FormValidationResult;
import com.eaio.workflow.domain.form.FormTemplate;
import com.eaio.workflow.domain.definition.ProcessDefinition;
import com.eaio.workflow.domain.definition.ProcessFormBinding;
import com.eaio.workflow.infrastructure.persistence.mapper.FormTemplateMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessDefinitionMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessFormBindingMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class FormAppServiceTest {

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, FormTemplate.class);
    }

    private static final long USER = 99L;
    private static final long TEMPLATE_ID = 11L;
    private static final long NEW_ID = 88L;

    private final FormTemplateMapper templateMapper = mock(FormTemplateMapper.class);
    private final FormDataService formDataService = mock(FormDataService.class);
    private final IdGenerator idGenerator = mock(IdGenerator.class);
    private final TenantCtxProvider tenantCtxProvider = mock(TenantCtxProvider.class);
    private final ProcessFormBindingMapper bindingMapper = mock(ProcessFormBindingMapper.class);
    private final ProcessDefinitionMapper definitionMapper = mock(ProcessDefinitionMapper.class);
    private final FormAppService service = new FormAppService(templateMapper, formDataService,
            new FormValidator(), idGenerator, tenantCtxProvider, bindingMapper, definitionMapper);

    private Map<String, Object> schema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("amount", Map.of("type", "number", "minimum", 0));
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("required", List.of("amount"));
        schema.put("properties", properties);
        return schema;
    }

    private FormTemplate template(String status) {
        FormTemplate template = new FormTemplate();
        template.setId(TEMPLATE_ID);
        template.setFormKey("expense");
        template.setName("报销单");
        template.setFormVersion(1);
        template.setStatus(status);
        template.setSchemaJson(JsonUtils.toJson(schema()));
        template.setUiSchemaJson("{}");
        template.setVersion(0);
        template.setDeleted(false);
        return template;
    }

    @BeforeEach
    void setUp() {
        when(tenantCtxProvider.require()).thenReturn(new TenantContext(USER, "u", 1L, "/1", false, "s", 0));
        when(idGenerator.nextId()).thenReturn(NEW_ID);
        when(templateMapper.updateById(any(FormTemplate.class))).thenReturn(1);
    }

    private FormTemplateSaveCmd saveCmd(Long id) {
        return new FormTemplateSaveCmd(id, "expense", "报销单", schema(),
                Map.of("sections", List.of(Map.of("fields", List.of(Map.of("field", "amount", "widget", "number"))))),
                "描述");
    }

    @Test
    @DisplayName("模板详情回显已绑定的流程定义与节点")
    void getTemplateShowsBindings() {
        when(templateMapper.selectById(TEMPLATE_ID)).thenReturn(template("PUBLISHED"));
        ProcessFormBinding binding = new ProcessFormBinding();
        binding.setId(1L);
        binding.setDefinitionId(5L);
        binding.setNodeKey("START");
        binding.setFormTemplateId(TEMPLATE_ID);
        when(bindingMapper.selectList(any())).thenReturn(List.of(binding));
        ProcessDefinition definition = new ProcessDefinition();
        definition.setId(5L);
        definition.setDefKey("expense-process");
        definition.setDefVersion(2);
        when(definitionMapper.selectBatchIds(any())).thenReturn(List.of(definition));
        FormTemplateDTO dto = service.getTemplate(TEMPLATE_ID);
        assertThat(dto.bindings()).containsExactly("expense-process v2 / START");
    }

    @Test
    @DisplayName("创建草稿模板生成下一个版本并审计")
    void saveCreatesDraftVersion() throws Exception {
        when(templateMapper.selectOne(any())).thenReturn(null);
        FormTemplateDTO dto = service.save(saveCmd(null));
        ArgumentCaptor<FormTemplate> captor = ArgumentCaptor.forClass(FormTemplate.class);
        verify(templateMapper).insert(captor.capture());
        FormTemplate saved = captor.getValue();
        assertThat(saved.getId()).isEqualTo(NEW_ID);
        assertThat(saved.getFormVersion()).isEqualTo(1);
        assertThat(saved.getStatus()).isEqualTo("DRAFT");
        assertThat(saved.getCreatedBy()).isEqualTo(USER);
        assertThat(dto.status()).isEqualTo("DRAFT");
        assertThat(dto.schemaJson()).containsKey("properties");
        Method save = FormAppService.class.getMethod("save", FormTemplateSaveCmd.class);
        AuditLog audit = save.getAnnotation(AuditLog.class);
        assertThat(audit).isNotNull();
        assertThat(audit.objectType()).isEqualTo("form_template");
    }

    @Test
    @DisplayName("同一 formKey 再次创建生成递增版本")
    void saveCreatesNextVersion() {
        FormTemplate latest = template("PUBLISHED");
        latest.setFormVersion(2);
        when(templateMapper.selectOne(any())).thenReturn(latest);
        service.save(saveCmd(null));
        ArgumentCaptor<FormTemplate> captor = ArgumentCaptor.forClass(FormTemplate.class);
        verify(templateMapper).insert(captor.capture());
        assertThat(captor.getValue().getFormVersion()).isEqualTo(3);
        assertThat(captor.getValue().getStatus()).isEqualTo("DRAFT");
    }

    @Test
    @DisplayName("草稿模板允许修改并保留状态")
    void saveUpdatesDraft() {
        when(templateMapper.selectById(TEMPLATE_ID)).thenReturn(template("DRAFT"));
        FormTemplateDTO dto = service.save(saveCmd(TEMPLATE_ID));
        assertThat(dto.id()).isEqualTo(TEMPLATE_ID);
        verify(templateMapper).updateById(any(FormTemplate.class));
    }

    @Test
    @DisplayName("已发布模板不可修改返回 23017")
    void saveRejectsPublishedUpdate() {
        when(templateMapper.selectById(TEMPLATE_ID)).thenReturn(template("PUBLISHED"));
        assertThatThrownBy(() -> service.save(saveCmd(TEMPLATE_ID)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("PUBLISHED")
                .extracting(e -> ((BusinessException) e).getCode()).isEqualTo(23017);
        verify(templateMapper, never()).updateById(any(FormTemplate.class));
    }

    @Test
    @DisplayName("非法 Schema 与 uiSchema 在保存时返回 23015")
    void saveRejectsInvalidSchema() {
        Map<String, Object> bad = new LinkedHashMap<>();
        bad.put("type", "object");
        bad.put("$ref", "x");
        assertThatThrownBy(() -> service.save(new FormTemplateSaveCmd(null, "expense", "报销单", bad, null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode()).isEqualTo(23015);
        Map<String, Object> badUi = Map.of("sections", List.of(Map.of("fields",
                List.of(Map.of("field", "amount", "widget", "unknown")))));
        assertThatThrownBy(() -> service.save(new FormTemplateSaveCmd(null, "expense", "报销单", schema(), badUi, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode()).isEqualTo(23015);
        verify(templateMapper, never()).insert(any(FormTemplate.class));
    }

    @Test
    @DisplayName("发布草稿写入 PUBLISHED 与 STRONG 审计")
    void publishDraft() throws Exception {
        when(templateMapper.selectById(TEMPLATE_ID)).thenReturn(template("DRAFT"));
        FormTemplateDTO dto = service.publish(TEMPLATE_ID);
        assertThat(dto.status()).isEqualTo("PUBLISHED");
        assertThat(dto.publishedAt()).isNotNull();
        ArgumentCaptor<FormTemplate> captor = ArgumentCaptor.forClass(FormTemplate.class);
        verify(templateMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("PUBLISHED");
        assertThat(captor.getValue().getPublishedBy()).isEqualTo(USER);
        Method publish = FormAppService.class.getMethod("publish", long.class);
        AuditLog audit = publish.getAnnotation(AuditLog.class);
        assertThat(audit).isNotNull();
        assertThat(audit.mode()).isEqualTo(AuditMode.STRONG);
        assertThat(audit.objectType()).isEqualTo("form_template");
    }

    @Test
    @DisplayName("已发布模板不可重复发布")
    void publishRejectsNonDraft() {
        when(templateMapper.selectById(TEMPLATE_ID)).thenReturn(template("PUBLISHED"));
        assertThatThrownBy(() -> service.publish(TEMPLATE_ID))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode()).isEqualTo(23017);
    }

    @Test
    @DisplayName("归档已发布模板为 ARCHIVED，草稿不可归档")
    void archiveTransitions() {
        when(templateMapper.selectById(TEMPLATE_ID)).thenReturn(template("PUBLISHED"));
        service.archive(TEMPLATE_ID);
        ArgumentCaptor<FormTemplate> captor = ArgumentCaptor.forClass(FormTemplate.class);
        verify(templateMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("ARCHIVED");
        when(templateMapper.selectById(TEMPLATE_ID)).thenReturn(template("DRAFT"));
        assertThatThrownBy(() -> service.archive(TEMPLATE_ID))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode()).isEqualTo(23017);
    }

    @Test
    @DisplayName("模板不存在返回 23014")
    void missingTemplateRejected() {
        when(templateMapper.selectById(TEMPLATE_ID)).thenReturn(null);
        assertThatThrownBy(() -> service.getTemplate(TEMPLATE_ID))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode()).isEqualTo(23014);
    }

    @Test
    @DisplayName("分页查询返回记录并拒绝非法状态")
    void getPageReturnsRecords() {
        when(templateMapper.selectPage(any(Page.class), any())).thenAnswer(invocation -> {
            Page<FormTemplate> page = invocation.getArgument(0);
            page.setRecords(List.of(template("DRAFT")));
            page.setTotal(1);
            return page;
        });
        PageResult<FormTemplateDTO> result = service.getPage(new FormTemplateQuery(null, "DRAFT", null, 1, 10));
        assertThat(result.getRecords()).hasSize(1);
        assertThat(result.getRecords().get(0).formKey()).isEqualTo("expense");
        assertThatThrownBy(() -> service.getPage(new FormTemplateQuery(null, "BAD", null, 1, 10)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode()).isEqualTo(23017);
    }

    @Test
    @DisplayName("前端预校验返回字段错误")
    void validateReturnsErrors() {
        when(templateMapper.selectById(TEMPLATE_ID)).thenReturn(template("PUBLISHED"));
        FormValidationResult bad = service.validate(TEMPLATE_ID, Map.of("amount", "x"));
        assertThat(bad.valid()).isFalse();
        assertThat(bad.errors()).extracting("field").contains("amount");
        FormValidationResult good = service.validate(TEMPLATE_ID, Map.of("amount", 3));
        assertThat(good.valid()).isTrue();
    }

    @Test
    @DisplayName("GetData 委托表单数据服务")
    void getDataDelegates() {
        service.getData(3L, "START");
        verify(formDataService).getData(3L, "START");
    }
}
