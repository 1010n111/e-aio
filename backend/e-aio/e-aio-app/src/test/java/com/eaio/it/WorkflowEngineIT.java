package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import javax.sql.DataSource;

import org.flowable.engine.ProcessEngine;
import org.flowable.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.flowable.engine.repository.Deployment;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.job.service.impl.asyncexecutor.AsyncExecutor;
import org.flowable.task.api.Task;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@DisplayName("Flowable 7.1 内嵌引擎（M5 风险门禁）")
class WorkflowEngineIT extends IntegrationTestBase {

    private static final String MINIMAL_BPMN = """
            <?xml version="1.0" encoding="UTF-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:flowable="http://flowable.org/bpmn"
                         targetNamespace="http://eaio.test/workflow">
              <process id="minimalUserTask" name="最小用户任务" isExecutable="true">
                <startEvent id="start"/>
                <sequenceFlow id="flow1" sourceRef="start" targetRef="approve"/>
                <userTask id="approve" name="审批" flowable:assignee="1001"/>
                <sequenceFlow id="flow2" sourceRef="approve" targetRef="end"/>
                <endEvent id="end"/>
              </process>
            </definitions>
            """;

    private static final AtomicLong IDS = new AtomicLong(System.currentTimeMillis() * 1000);

    @Autowired
    private ProcessEngine processEngine;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("引擎启动关闭自动建表/IDM/异步执行器，Schema 由 Flyway 管理")
    void startsWithApprovedFlowableFlagsAndMigratedSchema() {
        assertThat(processEngine.getName()).isEqualTo("eaio-workflow");
        ProcessEngineConfigurationImpl config =
                (ProcessEngineConfigurationImpl) processEngine.getProcessEngineConfiguration();
        assertThat(config.getDatabaseType()).isEqualTo("postgres");
        assertThat(config.getDatabaseSchemaUpdate()).isEqualTo("false");
        assertThat(config.getDatabaseTablePrefix()).isEqualTo("eaio_workflow.");
        assertThat(config.isTablePrefixIsSchema()).isTrue();
        assertThat(config.isDisableIdmEngine()).isTrue();
        assertThat(config.isDisableEventRegistry()).isTrue();
        AsyncExecutor asyncExecutor = config.getJobServiceConfiguration().getAsyncExecutor();
        assertThat(asyncExecutor == null || !asyncExecutor.isActive()).isTrue();

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertThat(jdbc.queryForObject(
                "select value_ from eaio_workflow.act_ge_property where name_ = 'schema.version'", String.class))
                .isEqualTo(ProcessEngine.VERSION);
        List<Map<String, Object>> history = jdbc.queryForList(
                "select version, success from eaio_workflow.flyway_schema_history order by installed_rank");
        assertThat(history).extracting(row -> (String) row.get("version"))
                .filteredOn(Objects::nonNull).containsExactly("1", "2", "3", "4");
        assertThat(history).allSatisfy(row -> assertThat(row.get("success")).isEqualTo(true));
        Integer tables = jdbc.queryForObject("""
                select count(*) from information_schema.tables
                where table_schema = 'eaio_workflow'
                  and table_name in ('act_re_procdef', 'act_ru_task', 'act_hi_procinst', 'act_ge_bytearray',
                                     'act_ru_execution', 'process_definition', 'form_template', 'event_consume_record')
                """, Integer.class);
        assertThat(tables).isEqualTo(8);
    }

    @Test
    @DisplayName("最小用户任务：部署、启动、完成且与业务事务一起提交")
    void deploysStartsAndCompletesMinimalUserTaskInTransaction() {
        ProcessDefinition definition = deployMinimal();
        String[] ids = new String[2];
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> {
            ProcessInstance instance = processEngine.getRuntimeService()
                    .startProcessInstanceById(definition.getId(), Map.of("amount", 100));
            Task task = processEngine.getTaskService().createTaskQuery()
                    .processInstanceId(instance.getId()).singleResult();
            assertThat(task).isNotNull();
            assertThat(task.getAssignee()).isEqualTo("1001");
            processEngine.getTaskService().complete(task.getId());
            ids[0] = instance.getId();
            ids[1] = task.getId();
        });

        assertThat(processEngine.getRuntimeService().createProcessInstanceQuery()
                .processInstanceId(ids[0]).count()).isZero();
        assertThat(processEngine.getTaskService().createTaskQuery()
                .processInstanceId(ids[0]).count()).isZero();
        assertThat(processEngine.getHistoryService().createHistoricProcessInstanceQuery()
                .processInstanceId(ids[0]).singleResult().getEndTime()).isNotNull();
        assertThat(processEngine.getHistoryService().createHistoricTaskInstanceQuery()
                .taskId(ids[1]).singleResult().getEndTime()).isNotNull();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertThat(jdbc.queryForObject(
                "select count(*) from eaio_workflow.act_hi_procinst where proc_inst_id_ = ?",
                Integer.class, ids[0])).isEqualTo(1);
    }

    @Test
    @DisplayName("同一事务内回滚：引擎运行态与业务表写入一起撤销")
    void rollsBackEngineAndBusinessWritesTogether() {
        ProcessDefinition definition = deployMinimal();
        String[] processInstanceId = new String[1];
        String eventId = "rollback-" + UUID.randomUUID();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            ProcessInstance instance = processEngine.getRuntimeService().startProcessInstanceById(definition.getId());
            processInstanceId[0] = instance.getId();
            Task task = processEngine.getTaskService().createTaskQuery()
                    .processInstanceId(instance.getId()).singleResult();
            processEngine.getTaskService().setAssignee(task.getId(), "2002");
            jdbc.update("""
                    insert into eaio_workflow.event_consume_record (id, event_id, consumer)
                    values (?, ?, ?)
                    """, IDS.incrementAndGet(), eventId, "it");
            throw new IllegalStateException("force rollback");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(jdbc.queryForObject(
                "select count(*) from eaio_workflow.act_ru_execution where proc_inst_id_ = ?",
                Integer.class, processInstanceId[0])).isZero();
        assertThat(jdbc.queryForObject(
                "select count(*) from eaio_workflow.act_hi_procinst where proc_inst_id_ = ?",
                Integer.class, processInstanceId[0])).isZero();
        assertThat(jdbc.queryForObject(
                "select count(*) from eaio_workflow.event_consume_record where event_id = ?",
                Integer.class, eventId)).isZero();
    }

    private ProcessDefinition deployMinimal() {
        Deployment deployment = processEngine.getRepositoryService().createDeployment()
                .name("minimal-" + UUID.randomUUID())
                .addString("minimal.bpmn20.xml", MINIMAL_BPMN)
                .deploy();
        return processEngine.getRepositoryService().createProcessDefinitionQuery()
                .deploymentId(deployment.getId()).singleResult();
    }
}
