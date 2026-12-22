package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicLong;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.api.dto.FormDataDTO;
import com.eaio.workflow.api.dto.FormTemplateDTO;
import com.eaio.workflow.api.dto.FormTemplateSaveCmd;
import com.eaio.workflow.api.dto.FormValidationResult;
import com.eaio.workflow.application.form.FormAppService;
import com.eaio.workflow.application.form.FormDataService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@DisplayName("表单模板与表单数据（容器化集成）")
class FormTemplateIT extends IntegrationTestBase {

    private static final long ORG_ID = 9400L;
    private static final long USER_ID = 9401L;
    private static final AtomicLong IDS = new AtomicLong(System.currentTimeMillis() * 1000);

    @TestConfiguration
    static class TenantStub {
        @Bean
        @Primary
        TenantCtxProvider tenantCtxProvider() {
            TenantContext context = new TenantContext(USER_ID, "it-form", ORG_ID, "/9400", false, "it", 0);
            return new TenantCtxProvider() {
                @Override
                public Optional<TenantContext> current() {
                    return Optional.of(context);
                }

                @Override
                public TenantContext require() {
                    return context;
                }

                @Override
                public Optional<Long> currentOrgId() {
                    return Optional.of(ORG_ID);
                }

                @Override
                public <T> T runAs(long orgId, Callable<T> action) {
                    try {
                        return action.call();
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }

                @Override
                public void runAs(long orgId, Runnable action) {
                    action.run();
                }
            };
        }
    }

    @Autowired
    private FormAppService formAppService;

    @Autowired
    private FormDataService formDataService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private Map<String, Object> schema;

    @BeforeEach
    void prepareSchema() {
        schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("required", List.of("amount", "kind"));
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("amount", Map.of("type", "number", "minimum", 0, "maximum", 100000));
        properties.put("kind", Map.of("type", "string", "enum", List.of("A", "B")));
        properties.put("memo", Map.of("type", "string", "maxLength", 20, "readOnly", true));
        properties.put("code", Map.of("type", "string", "pattern", "^[A-Z]{2}\\d{2}$"));
        schema.put("properties", properties);
    }

    @Test
    @DisplayName("模板草稿保存、发布不可修改、归档及非法 Schema 拒绝")
    void templateLifecycleAndValidation() {
        String formKey = "form-it-" + UUID.randomUUID();
        FormTemplateDTO draft = formAppService.save(new FormTemplateSaveCmd(
                null, formKey, "集成表单", schema, Map.of("sections", List.of()), "it"));
        assertThat(draft.status()).isEqualTo("DRAFT");
        assertThat(draft.formVersion()).isEqualTo(1);

        FormValidationResult ok = formAppService.validate(draft.id(),
                Map.of("amount", 12.5, "kind", "A", "code", "AB12"));
        assertThat(ok.valid()).isTrue();

        FormValidationResult bad = formAppService.validate(draft.id(),
                Map.of("amount", 12.5, "kind", "C", "unknown", 1));
        assertThat(bad.valid()).isFalse();
        assertThat(bad.errors()).extracting(e -> e.field()).contains("kind", "unknown");

        FormTemplateDTO published = formAppService.publish(draft.id());
        assertThat(published.status()).isEqualTo("PUBLISHED");
        assertThat(published.publishedAt()).isNotNull();

        assertThatThrownBy(() -> formAppService.save(new FormTemplateSaveCmd(
                draft.id(), formKey, "改名", schema, null, "it")))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(WorkflowErrorCode.WF_FORM_TEMPLATE_STATUS_INVALID.getCode());
        assertThatThrownBy(() -> formAppService.publish(draft.id()))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(WorkflowErrorCode.WF_FORM_TEMPLATE_STATUS_INVALID.getCode());

        formAppService.archive(draft.id());
        assertThat(formAppService.getTemplate(draft.id()).status()).isEqualTo("ARCHIVED");
        assertThatThrownBy(() -> formAppService.archive(draft.id()))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(WorkflowErrorCode.WF_FORM_TEMPLATE_STATUS_INVALID.getCode());

        String badKey = "bad-it-" + UUID.randomUUID();
        assertThatThrownBy(() -> formAppService.save(new FormTemplateSaveCmd(
                null, badKey, "非法模板", Map.of("type", "object", "$ref", "#/x"), null, "it")))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(WorkflowErrorCode.WF_FORM_SCHEMA_INVALID.getCode());
    }

    @Test
    @DisplayName("实例表单数据校验、保存、回显与事务失败回滚")
    void instanceFormDataSaveEchoAndRollback() {
        String formKey = "form-data-it-" + UUID.randomUUID();
        FormTemplateDTO template = formAppService.save(new FormTemplateSaveCmd(
                null, formKey, "数据表单", schema, null, "it"));
        FormTemplateDTO published = formAppService.publish(template.id());

        long definitionId = IDS.incrementAndGet();
        jdbc.update("""
                insert into eaio_workflow.process_definition
                  (id, def_key, name, def_version, bpmn_xml)
                values (?, ?, ?, ?, ?)
                """, definitionId, formKey + "-def", "数据流程", 1, "<definitions/>");
        long bindingId = IDS.incrementAndGet();
        jdbc.update("""
                insert into eaio_workflow.process_form_binding
                  (id, definition_id, node_key, form_template_id)
                values (?, ?, ?, ?)
                """, bindingId, definitionId, "START", published.id());
        long instanceId = IDS.incrementAndGet();
        jdbc.update("""
                insert into eaio_workflow.process_instance
                  (id, definition_id, def_key, def_version, flowable_instance_id,
                   biz_type, biz_id, title, initiator_id, org_id)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, instanceId, definitionId, formKey + "-def", 1, "pi-" + instanceId,
                "it", "biz-" + instanceId, "集成实例", USER_ID, ORG_ID);

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("amount", 100);
        input.put("kind", "B");
        input.put("memo", "client");
        input.put("code", "AB12");
        FormDataService.FormSubmission submission = formDataService.prepare(
                definitionId, "START", input, Map.of("memo", "served"));
        assertThat(submission).isNotNull();
        assertThat(submission.data()).containsEntry("memo", "served");

        assertThatThrownBy(() -> formDataService.prepare(
                definitionId, "START", Map.of("amount", 1, "kind", "A", "unknown", true), Map.of()))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(WorkflowErrorCode.WF_FORM_DATA_INVALID.getCode());

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            formDataService.save(instanceId, "START", submission, USER_ID, Instant.now());
            throw new IllegalStateException("force rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject(
                "select count(*) from eaio_workflow.form_data where instance_id = ?",
                Integer.class, instanceId)).isZero();

        tx.executeWithoutResult(status ->
                formDataService.save(instanceId, "START", submission, USER_ID, Instant.now()));
        FormDataDTO saved = formDataService.getData(instanceId, "START");
        assertThat(saved).isNotNull();
        assertThat(saved.formTemplateId()).isEqualTo(published.id());
        assertThat(saved.formVersion()).isEqualTo(1);
        assertThat(saved.dataJson()).containsEntry("amount", 100).containsEntry("memo", "served");

        Map<String, Object> updated = new LinkedHashMap<>();
        updated.put("amount", 200);
        updated.put("kind", "A");
        updated.put("memo", "again");
        FormDataService.FormSubmission second = formDataService.prepare(
                definitionId, "START", updated, Map.of("memo", "served2"));
        tx.executeWithoutResult(status ->
                formDataService.save(instanceId, "START", second, USER_ID, Instant.now()));
        assertThat(jdbc.queryForObject(
                "select count(*) from eaio_workflow.form_data where instance_id = ? and node_key = 'START'",
                Integer.class, instanceId)).isEqualTo(1);
        assertThat(formDataService.getData(instanceId, "START").dataJson())
                .containsEntry("amount", 200)
                .containsEntry("memo", "served2");
    }
}
