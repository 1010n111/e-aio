package com.eaio.workflow.application.form;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.workflow.api.dto.FormDataDTO;
import com.eaio.workflow.domain.definition.ProcessFormBinding;
import com.eaio.workflow.domain.form.FormData;
import com.eaio.workflow.domain.form.FormTemplate;
import com.eaio.workflow.infrastructure.persistence.mapper.FormDataMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.FormTemplateMapper;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessFormBindingMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class FormDataServiceTest {

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, FormTemplate.class);
        TableInfoHelper.initTableInfo(assistant, FormData.class);
        TableInfoHelper.initTableInfo(assistant, ProcessFormBinding.class);
    }

    private static final long DEF_ID = 5L;
    private static final long TEMPLATE_ID = 7L;
    private static final long INSTANCE_ID = 10L;
    private static final long USER = 99L;
    private static final long NEW_DATA_ID = 55L;

    private final FormTemplateMapper templateMapper = mock(FormTemplateMapper.class);
    private final FormDataMapper formDataMapper = mock(FormDataMapper.class);
    private final ProcessFormBindingMapper bindingMapper = mock(ProcessFormBindingMapper.class);
    private final IdGenerator idGenerator = mock(IdGenerator.class);
    private final FormDataService service = new FormDataService(templateMapper, formDataMapper, bindingMapper,
            new FormValidator(), idGenerator);

    private FormTemplate template;

    private Map<String, Object> schema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("amount", Map.of("type", "number", "minimum", 0));
        properties.put("memo", Map.of("type", "string", "maxLength", 5, "readOnly", true));
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("required", List.of("amount"));
        schema.put("properties", properties);
        return schema;
    }

    @BeforeEach
    void setUp() {
        template = new FormTemplate();
        template.setId(TEMPLATE_ID);
        template.setFormKey("expense");
        template.setFormVersion(1);
        template.setStatus("PUBLISHED");
        template.setSchemaJson(JsonUtils.toJson(schema()));
        when(templateMapper.selectById(TEMPLATE_ID)).thenReturn(template);
        when(idGenerator.nextId()).thenReturn(NEW_DATA_ID);
    }

    private void bind(String nodeKey) {
        ProcessFormBinding binding = new ProcessFormBinding();
        binding.setId(1L);
        binding.setDefinitionId(DEF_ID);
        binding.setNodeKey(nodeKey);
        binding.setFormTemplateId(TEMPLATE_ID);
        when(bindingMapper.selectOne(any())).thenReturn(binding);
    }

    @Test
    @DisplayName("节点未绑定表单时返回 null")
    void prepareWithoutBindingReturnsNull() {
        assertThat(service.prepare(DEF_ID, "START", Map.of("x", 1), Map.of())).isNull();
        assertThat(service.hasBinding(DEF_ID, "START")).isFalse();
    }

    @Test
    @DisplayName("节点绑定表单时 hasBinding 返回 true")
    void hasBindingReflectsBinding() {
        bind("START");
        assertThat(service.hasBinding(DEF_ID, "START")).isTrue();
    }

    @Test
    @DisplayName("只读字段取流程变量值并扁平化可写字段")
    void prepareAppliesReadOnly() {
        bind("START");
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("memo", "srv");
        FormDataService.FormSubmission submission = service.prepare(DEF_ID, "START",
                Map.of("amount", 10, "memo", "client"), variables);
        assertThat(submission).isNotNull();
        assertThat(submission.templateId()).isEqualTo(TEMPLATE_ID);
        assertThat(submission.templateVersion()).isEqualTo(1);
        assertThat(submission.data().get("memo")).isEqualTo("srv");
        assertThat(submission.flattened()).containsEntry("amount", 10).containsEntry("memo", "srv");
    }

    @Test
    @DisplayName("未知字段返回 23016 且携带字段错误")
    void prepareUnknownFieldRejected() {
        bind("approve");
        assertThatThrownBy(() -> service.prepare(DEF_ID, "approve",
                Map.of("amount", 1, "extra", true), Map.of()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("extra")
                .satisfies(e -> {
                    BusinessException ex = (BusinessException) e;
                    assertThat(ex.getCode()).isEqualTo(23016);
                    assertThat(ex.getData()).isNotNull();
                });
    }

    @Test
    @DisplayName("必填缺失或类型变化返回 23016")
    void prepareInvalidDataRejected() {
        bind("approve");
        assertThatThrownBy(() -> service.prepare(DEF_ID, "approve", Map.of(), Map.of()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode()).isEqualTo(23016);
        assertThatThrownBy(() -> service.prepare(DEF_ID, "approve", Map.of("amount", "10"), Map.of()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("amount")
                .extracting(e -> ((BusinessException) e).getCode()).isEqualTo(23016);
    }

    @Test
    @DisplayName("合并变量时同名类型变化返回 23019")
    void mergeVariablesTypeChangeRejected() {
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("amount", "text");
        FormDataService.FormSubmission submission = new FormDataService.FormSubmission(TEMPLATE_ID, 1,
                Map.of("amount", 10), Map.of("amount", 10));
        assertThatThrownBy(() -> service.mergeVariables(variables, submission))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("amount")
                .extracting(e -> ((BusinessException) e).getCode()).isEqualTo(23019);
    }

    @Test
    @DisplayName("合并变量同名同类型覆盖成功")
    void mergeVariablesOverwritesSameType() {
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("amount", 1);
        FormDataService.FormSubmission submission = new FormDataService.FormSubmission(TEMPLATE_ID, 1,
                Map.of("amount", 10), Map.of("amount", 10));
        service.mergeVariables(variables, submission);
        assertThat(variables.get("amount")).isEqualTo(10);
    }

    @Test
    @DisplayName("首次保存插入 form_data 并记录模板版本")
    void saveInsertsRow() {
        when(formDataMapper.selectOne(any())).thenReturn(null);
        FormDataService.FormSubmission submission = new FormDataService.FormSubmission(TEMPLATE_ID, 2,
                Map.of("amount", 10), Map.of("amount", 10));
        service.save(INSTANCE_ID, "START", submission, USER, Instant.parse("2026-12-22T04:00:00Z"));
        ArgumentCaptor<FormData> captor = ArgumentCaptor.forClass(FormData.class);
        verify(formDataMapper).insert(captor.capture());
        FormData saved = captor.getValue();
        assertThat(saved.getId()).isEqualTo(NEW_DATA_ID);
        assertThat(saved.getInstanceId()).isEqualTo(INSTANCE_ID);
        assertThat(saved.getNodeKey()).isEqualTo("START");
        assertThat(saved.getFormTemplateId()).isEqualTo(TEMPLATE_ID);
        assertThat(saved.getFormVersion()).isEqualTo(2);
        assertThat(saved.getDataJson()).contains("10");
        assertThat(saved.getCreatedBy()).isEqualTo(USER);
    }

    @Test
    @DisplayName("同实例同节点重复保存走更新")
    void saveUpdatesExistingRow() {
        FormData existing = new FormData();
        existing.setId(9L);
        existing.setInstanceId(INSTANCE_ID);
        existing.setNodeKey("approve");
        existing.setDataJson("{}");
        when(formDataMapper.selectOne(any())).thenReturn(existing);
        FormDataService.FormSubmission submission = new FormDataService.FormSubmission(TEMPLATE_ID, 1,
                Map.of("amount", 20), Map.of("amount", 20));
        service.save(INSTANCE_ID, "approve", submission, USER, Instant.parse("2026-12-22T04:00:00Z"));
        verify(formDataMapper).updateById(existing);
        verify(formDataMapper, never()).insert(any(FormData.class));
        assertThat(existing.getDataJson()).contains("20");
    }

    @Test
    @DisplayName("getData 回显已保存表单数据")
    void getDataReturnsStoredPayload() {
        FormData existing = new FormData();
        existing.setId(9L);
        existing.setInstanceId(INSTANCE_ID);
        existing.setNodeKey("START");
        existing.setFormTemplateId(TEMPLATE_ID);
        existing.setFormVersion(1);
        existing.setDataJson("{\"amount\":10}");
        when(formDataMapper.selectOne(any())).thenReturn(existing);
        FormDataDTO dto = service.getData(INSTANCE_ID, "START");
        assertThat(dto.id()).isEqualTo(9L);
        assertThat(dto.dataJson()).containsEntry("amount", 10);
    }

    @Test
    @DisplayName("未保存数据时 getData 返回 null")
    void getDataAbsentReturnsNull() {
        when(formDataMapper.selectOne(any())).thenReturn(null);
        assertThat(service.getData(INSTANCE_ID, "START")).isNull();
    }
}
