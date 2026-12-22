package com.eaio.arch;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;

import com.eaio.approval.application.action.ApprovalActionService;
import com.eaio.approval.application.outbox.ApprovalOutboxService;
import com.eaio.approval.application.rule.ApprovalRuleService;
import com.eaio.approval.application.submit.ApprovalSubmissionService;
import com.eaio.approval.infrastructure.web.ApprovalController;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditLog;
import com.eaio.audit.api.AuditMode;
import com.eaio.workflow.application.definition.DefinitionAppService;
import com.eaio.workflow.application.form.FormAppService;
import com.eaio.workflow.application.instance.InstanceAppService;
import com.eaio.workflow.application.instance.TaskAppService;
import com.eaio.workflow.application.outbox.WorkflowOutboxService;
import com.eaio.workflow.infrastructure.web.DefinitionController;
import com.eaio.workflow.infrastructure.web.FormController;
import com.eaio.workflow.infrastructure.web.InstanceController;
import com.eaio.workflow.infrastructure.web.TaskController;
import com.eaio.workflow.infrastructure.web.WorkflowEventController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

@DisplayName("P1-6 控制器权限与审计覆盖清单")
class WorkflowApprovalSecurityContractTest {

    private static final List<Class<?>> CONTROLLERS = List.of(
            DefinitionController.class,
            FormController.class,
            InstanceController.class,
            TaskController.class,
            WorkflowEventController.class,
            ApprovalController.class);

    @Test
    @DisplayName("所有暴露的控制器方法都声明 @PreAuthorize")
    void everyControllerEndpointRequiresPreAuthorize() {
        for (Class<?> controller : CONTROLLERS) {
            for (Method method : controller.getDeclaredMethods()) {
                if (method.isSynthetic() || method.isBridge() || !Modifier.isPublic(method.getModifiers())) {
                    continue;
                }
                assertThat(method.getAnnotation(PreAuthorize.class))
                        .as("%s#%s", controller.getSimpleName(), method.getName())
                        .isNotNull();
            }
        }
    }

    @Test
    @DisplayName("审计事件清单与 STRONG 模式一致")
    void auditAnnotationsCoverRequiredOperations() {
        List<AuditExpectation> expected = List.of(
                new AuditExpectation(DefinitionAppService.class, "save", "workflow", AuditAction.CREATE,
                        "workflow_definition", AuditMode.ASYNC),
                new AuditExpectation(DefinitionAppService.class, "publish", "workflow", AuditAction.UPDATE,
                        "workflow_definition", AuditMode.STRONG),
                new AuditExpectation(DefinitionAppService.class, "suspend", "workflow", AuditAction.UPDATE,
                        "workflow_definition", AuditMode.ASYNC),
                new AuditExpectation(DefinitionAppService.class, "resume", "workflow", AuditAction.UPDATE,
                        "workflow_definition", AuditMode.ASYNC),
                new AuditExpectation(DefinitionAppService.class, "archive", "workflow", AuditAction.ARCHIVE,
                        "workflow_definition", AuditMode.ASYNC),
                new AuditExpectation(DefinitionAppService.class, "delete", "workflow", AuditAction.DELETE,
                        "workflow_definition", AuditMode.ASYNC),
                new AuditExpectation(InstanceAppService.class, "start", "workflow", AuditAction.SUBMIT,
                        "workflow_instance", AuditMode.ASYNC),
                new AuditExpectation(InstanceAppService.class, "suspend", "workflow", AuditAction.UPDATE,
                        "workflow_instance", AuditMode.ASYNC),
                new AuditExpectation(InstanceAppService.class, "resume", "workflow", AuditAction.UPDATE,
                        "workflow_instance", AuditMode.ASYNC),
                new AuditExpectation(InstanceAppService.class, "terminate", "workflow", AuditAction.UPDATE,
                        "workflow_instance", AuditMode.ASYNC),
                new AuditExpectation(InstanceAppService.class, "withdraw", "workflow", AuditAction.UPDATE,
                        "workflow_instance", AuditMode.ASYNC),
                new AuditExpectation(TaskAppService.class, "complete", "workflow", AuditAction.UPDATE,
                        "workflow_task", AuditMode.ASYNC),
                new AuditExpectation(TaskAppService.class, "transfer", "workflow", AuditAction.UPDATE,
                        "workflow_task", AuditMode.ASYNC),
                new AuditExpectation(TaskAppService.class, "addSign", "workflow", AuditAction.UPDATE,
                        "workflow_task", AuditMode.ASYNC),
                new AuditExpectation(TaskAppService.class, "urge", "workflow", AuditAction.UPDATE,
                        "workflow_task", AuditMode.ASYNC),
                new AuditExpectation(FormAppService.class, "save", "workflow", AuditAction.CREATE,
                        "form_template", AuditMode.ASYNC),
                new AuditExpectation(FormAppService.class, "publish", "workflow", AuditAction.UPDATE,
                        "form_template", AuditMode.STRONG),
                new AuditExpectation(FormAppService.class, "archive", "workflow", AuditAction.ARCHIVE,
                        "form_template", AuditMode.ASYNC),
                new AuditExpectation(ApprovalSubmissionService.class, "submit", "approval", AuditAction.SUBMIT,
                        "approval_record", AuditMode.ASYNC),
                new AuditExpectation(ApprovalActionService.class, "approve", "approval", AuditAction.APPROVE,
                        "approval_record", AuditMode.ASYNC),
                new AuditExpectation(ApprovalActionService.class, "reject", "approval", AuditAction.REJECT,
                        "approval_record", AuditMode.ASYNC),
                new AuditExpectation(ApprovalActionService.class, "transfer", "approval", AuditAction.UPDATE,
                        "approval_record", AuditMode.ASYNC),
                new AuditExpectation(ApprovalActionService.class, "addSign", "approval", AuditAction.UPDATE,
                        "approval_record", AuditMode.ASYNC),
                new AuditExpectation(ApprovalActionService.class, "urge", "approval", AuditAction.UPDATE,
                        "approval_record", AuditMode.ASYNC),
                new AuditExpectation(ApprovalActionService.class, "withdraw", "approval", AuditAction.UPDATE,
                        "approval_record", AuditMode.ASYNC),
                new AuditExpectation(ApprovalRuleService.class, "saveRule", "approval", AuditAction.UPDATE,
                        "approval_rule", AuditMode.STRONG),
                new AuditExpectation(ApprovalRuleService.class, "deleteRule", "approval", AuditAction.DELETE,
                        "approval_rule", AuditMode.STRONG),
                new AuditExpectation(WorkflowOutboxService.class, "retry", "workflow", AuditAction.CONFIG,
                        "workflow_outbox", AuditMode.STRONG),
                new AuditExpectation(ApprovalOutboxService.class, "retry", "approval", AuditAction.CONFIG,
                        "approval_outbox", AuditMode.STRONG));

        for (AuditExpectation row : expected) {
            Method method = java.util.Arrays.stream(row.type().getDeclaredMethods())
                    .filter(m -> m.getName().equals(row.method()))
                    .findFirst().orElseThrow();
            AuditLog audit = method.getAnnotation(AuditLog.class);
            assertThat(audit).as("%s#%s", row.type().getSimpleName(), row.method()).isNotNull();
            assertThat(audit.module()).isEqualTo(row.module());
            assertThat(audit.action()).isEqualTo(row.action());
            assertThat(audit.objectType()).isEqualTo(row.objectType());
            assertThat(audit.mode()).isEqualTo(row.mode());
        }
    }

    private record AuditExpectation(Class<?> type, String method, String module, AuditAction action,
            String objectType, AuditMode mode) {
    }
}
