package com.eaio.audit.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.stream.Stream;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditLog;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSnapshotProvider;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.iam.api.TenantCtxProvider;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.support.TransactionOperations;

class AuditAspectTest {

    private enum TaskAction {
        APPROVE, REJECT
    }

    private record TaskCmd(long taskId, TaskAction action) {
    }

    private record TaskResult(long id) {
    }

    private record DefCmd(Long id, String name) {
    }

    private record DefResult(long id) {
    }

    static class DemoService {

        @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "workflow_task",
                objectId = "#cmd.taskId()", actionExpression = "#cmd.action().name()",
                objectIdAfter = "#result.id()", summary = "'处理流程任务 ' + #cmd.taskId()")
        public TaskResult complete(TaskCmd cmd) {
            return new TaskResult(0L);
        }

        @AuditLog(module = "workflow", action = AuditAction.CREATE, objectType = "workflow_definition",
                objectId = "#cmd.id()", actionExpression = "#cmd.id() == null ? 'CREATE' : 'UPDATE'",
                objectIdAfter = "#result.id()", summary = "'保存流程定义 ' + #cmd.name()")
        public DefResult save(DefCmd cmd) {
            return new DefResult(0L);
        }

        @AuditLog(module = "workflow", action = AuditAction.APPROVE, objectType = "approval_record",
                objectId = "#cmd.taskId()", actionExpression = "#cmd.action()",
                summary = "'审批任务 ' + #cmd.taskId()")
        public TaskResult approve(TaskCmd cmd) {
            return new TaskResult(0L);
        }

        @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "workflow_task",
                objectId = "#cmd.taskId()", summary = "'转办流程任务 ' + #cmd.taskId()")
        public TaskResult legacy(TaskCmd cmd) {
            return new TaskResult(0L);
        }

        @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "workflow_instance",
                objectId = "#instanceId", objectIdAfter = "#result", summary = "'生命周期 ' + #instanceId",
                captureBefore = true, captureAfter = true)
        public long lifecycle(long instanceId) {
            return 0L;
        }

        @AuditLog(module = "workflow", action = AuditAction.UPDATE, objectType = "workflow_task",
                objectId = "#cmd.taskId()", actionExpression = "#cmd.action().name()",
                objectIdAfter = "#result.id()", summary = "'驳回流程任务 ' + #cmd.taskId()")
        public TaskResult reject(TaskCmd cmd) {
            return new TaskResult(0L);
        }
    }

    private final AuditRecordGateway gateway = mock(AuditRecordGateway.class);
    private final AuditAsyncWriter asyncWriter = mock(AuditAsyncWriter.class);
    private final ObjectProvider<AuditSnapshotProvider> snapshotProviders = mock(ObjectProvider.class);
    private final ObjectProvider<TenantCtxProvider> tenantCtxProvider = mock(ObjectProvider.class);
    private final AuditAspect aspect = new AuditAspect(gateway, asyncWriter, snapshotProviders,
            tenantCtxProvider, TransactionOperations.withoutTransaction());
    private final DemoService target = new DemoService();

    private AuditEventCmd invoke(String methodName, Class<?>[] types, Object[] args, Object result,
            RuntimeException failure) throws Throwable {
        clearInvocations(asyncWriter);
        Method method = DemoService.class.getMethod(methodName, types);
        AuditLog auditLog = method.getAnnotation(AuditLog.class);
        MethodSignature signature = mock(MethodSignature.class);
        when(signature.getMethod()).thenReturn(method);
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
        when(pjp.getSignature()).thenReturn(signature);
        when(pjp.getArgs()).thenReturn(args);
        if (failure != null) {
            when(pjp.proceed()).thenThrow(failure);
        } else {
            when(pjp.proceed()).thenReturn(result);
        }
        if (failure != null) {
            assertThatThrownBy(() -> aspect.around(pjp, auditLog)).isSameAs(failure);
        } else {
            assertThat(aspect.around(pjp, auditLog)).isSameAs(result);
        }
        ArgumentCaptor<AuditEventCmd> captor = ArgumentCaptor.forClass(AuditEventCmd.class);
        verify(asyncWriter).write(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("actionExpression 支持返回字符串并按结果解析 objectIdAfter")
    void dynamicActionAndObjectIdAfter() throws Throwable {
        AuditEventCmd cmd = invoke("complete", new Class<?>[] {TaskCmd.class},
                new Object[] {new TaskCmd(10L, TaskAction.APPROVE)}, new TaskResult(200L), null);
        assertThat(cmd.action()).isEqualTo(AuditAction.APPROVE);
        assertThat(cmd.objectId()).isEqualTo("200");
        assertThat(cmd.summary()).isEqualTo("处理流程任务 10");
        assertThat(cmd.result()).isEqualTo(AuditResult.SUCCESS);
    }

    @Test
    @DisplayName("actionExpression 支持枚举返回以及保存的新建/更新分支")
    void actionExpressionSupportsEnumAndBranch() throws Throwable {
        AuditEventCmd approved = invoke("approve", new Class<?>[] {TaskCmd.class},
                new Object[] {new TaskCmd(11L, TaskAction.REJECT)}, new TaskResult(1L), null);
        assertThat(approved.action()).isEqualTo(AuditAction.REJECT);

        AuditEventCmd created = invoke("save", new Class<?>[] {DefCmd.class},
                new Object[] {new DefCmd(null, "expense")}, new DefResult(77L), null);
        assertThat(created.action()).isEqualTo(AuditAction.CREATE);
        assertThat(created.objectId()).isEqualTo("77");

        AuditEventCmd updated = invoke("save", new Class<?>[] {DefCmd.class},
                new Object[] {new DefCmd(5L, "expense")}, new DefResult(5L), null);
        assertThat(updated.action()).isEqualTo(AuditAction.UPDATE);
        assertThat(updated.objectId()).isEqualTo("5");
    }

    @Test
    @DisplayName("未声明表达式时保持原 action/objectId 行为")
    void legacyBehaviourPreserved() throws Throwable {
        AuditEventCmd cmd = invoke("legacy", new Class<?>[] {TaskCmd.class},
                new Object[] {new TaskCmd(15L, TaskAction.APPROVE)}, new TaskResult(9L), null);
        assertThat(cmd.action()).isEqualTo(AuditAction.UPDATE);
        assertThat(cmd.objectId()).isEqualTo("15");
        assertThat(cmd.summary()).isEqualTo("转办流程任务 15");
    }

    @Test
    @DisplayName("方法异常时回退前置 objectId 并保留动态 action")
    void failureFallsBackToPreObjectId() throws Throwable {
        AuditEventCmd cmd = invoke("reject", new Class<?>[] {TaskCmd.class},
                new Object[] {new TaskCmd(20L, TaskAction.REJECT)}, null,
                new IllegalStateException("boom"));
        assertThat(cmd.action()).isEqualTo(AuditAction.REJECT);
        assertThat(cmd.objectId()).isEqualTo("20");
        assertThat(cmd.result()).isEqualTo(AuditResult.FAILURE);
    }

    @Test
    @DisplayName("前置快照按前置 objectId，后置快照按 objectIdAfter")
    void snapshotsUseResolvedObjectIds() throws Throwable {
        AuditSnapshotProvider provider = mock(AuditSnapshotProvider.class);
        when(provider.objectType()).thenReturn("workflow_instance");
        when(provider.snapshot("10")).thenReturn(Map.of("value", 1));
        when(provider.snapshot("200")).thenReturn(Map.of("value", 2));
        when(snapshotProviders.orderedStream()).thenAnswer(invocation -> Stream.of(provider));
        AuditEventCmd cmd = invoke("lifecycle", new Class<?>[] {long.class},
                new Object[] {10L}, 200L, null);
        verify(provider, times(1)).snapshot("10");
        verify(provider, times(1)).snapshot("200");
        assertThat(cmd.objectId()).isEqualTo("200");
        assertThat(cmd.beforeValue()).containsEntry("value", 1);
        assertThat(cmd.afterValue()).containsEntry("value", 2);
    }
}
