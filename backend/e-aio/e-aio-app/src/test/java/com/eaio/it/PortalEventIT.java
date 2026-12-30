package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import javax.sql.DataSource;

import com.eaio.iam.api.events.OrgLifecycleChangedEvent;
import com.eaio.oa.api.TodoApi;
import com.eaio.oa.api.dto.ExternalTodoCmd;
import com.eaio.oa.todo.TodoAggregator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class PortalEventIT extends IntegrationTestBase {

    private static final AtomicReference<String> FAIL_SOURCE_ID = new AtomicReference<>();

    @TestConfiguration
    static class TodoFailureStubConfiguration {

        @Bean
        @Primary
        TodoApi todoApi(TodoAggregator delegate) {
            return (TodoApi) Proxy.newProxyInstance(TodoApi.class.getClassLoader(),
                    new Class<?>[] {TodoApi.class}, new InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                            Object result = method.invoke(delegate, args);
                            if ("createExternal".equals(method.getName()) && args != null && args.length == 1
                                    && args[0] instanceof ExternalTodoCmd cmd) {
                                String failSourceId = FAIL_SOURCE_ID.get();
                                if (failSourceId != null && failSourceId.equals(cmd.sourceId())) {
                                    throw new IllegalStateException("simulated todo failure");
                                }
                            }
                            return result;
                        }
                    });
        }
    }

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private DataSource dataSource;

    private JdbcTemplate jdbc;

    private long operatorId;

    @BeforeEach
    void setUp() {
        jdbc = new JdbcTemplate(dataSource);
        operatorId = OaItSupport.ensureAdmin(jdbc);
        FAIL_SOURCE_ID.set(null);
    }

    @AfterEach
    void clearFailure() {
        FAIL_SOURCE_ID.set(null);
    }

    @Test
    @DisplayName("目标状态事件生成交接待办、消费记录与审计，重复事件幂等只生成一条")
    void createsTodoAndIsIdempotentOnDuplicate() {
        long nodeId = randomNodeId();
        String eventId = "it-handover-" + UUID.randomUUID();
        String sourceId = sourceId(nodeId, eventId);

        publish(nodeId, eventId, "ACTIVE", "DEREGISTERED", 3, operatorId);

        Map<String, Object> record = jdbc.queryForMap(
                "select event_id, consumer, business_id from eaio_portal.event_consume_record "
                        + "where event_id = ?", eventId);
        assertThat(record.get("event_id")).isEqualTo(eventId);
        assertThat(record.get("consumer")).isEqualTo("portal-handover");
        assertThat(record.get("business_id")).isEqualTo(String.valueOf(nodeId));

        Map<String, Object> todo = jdbc.queryForMap(
                "select user_id, source_type, source_id, title, content, link, biz_type, biz_id, priority, "
                        + "extract(epoch from (due_at - now())) as due_seconds "
                        + "from eaio_oa.todo where source_id = ? and deleted = false",
                sourceId);
        assertThat(((Number) todo.get("user_id")).longValue()).isEqualTo(operatorId);
        assertThat(todo.get("source_type")).isEqualTo("PORTAL_HANDOVER");
        assertThat(todo.get("source_id")).isEqualTo(sourceId);
        assertThat(todo.get("biz_type")).isEqualTo("ORG_HANDOVER");
        assertThat(((Number) todo.get("biz_id")).longValue()).isEqualTo(nodeId);
        assertThat(todo.get("priority")).isEqualTo("HIGH");
        assertThat(todo.get("link")).isEqualTo("/oa/todo?sourceType=PORTAL_HANDOVER");
        assertThat(todo.get("title")).isEqualTo("组织交接待办：节点 " + nodeId + "（3 人待交接）");
        String content = (String) todo.get("content");
        assertThat(content)
                .contains("ACTIVE")
                .contains("DEREGISTERED")
                .contains("IT 注销原因")
                .contains("888");
        double dueSeconds = ((Number) todo.get("due_seconds")).doubleValue();
        assertThat(dueSeconds).isBetween(7 * 86400.0 - 30, 7 * 86400.0 + 30);

        assertThat(countAudit(eventId)).isEqualTo(1);

        publish(nodeId, eventId, "ACTIVE", "DEREGISTERED", 3, operatorId);

        assertThat(countRecord(eventId)).isEqualTo(1);
        assertThat(countTodo(sourceId)).isEqualTo(1);
        assertThat(countAudit(eventId)).isEqualTo(1);
    }

    @Test
    @DisplayName("TodoApi 异常时消费记录与待办同事务回滚，清除故障后重投成功")
    void rollsBackWhenTodoFailsAndRedeliverySucceeds() {
        long nodeId = randomNodeId();
        String eventId = "it-handover-fail-" + UUID.randomUUID();
        String sourceId = sourceId(nodeId, eventId);
        FAIL_SOURCE_ID.set(sourceId);

        assertThatThrownBy(() -> publish(nodeId, eventId, "ACTIVE", "DEREGISTERED", 2, operatorId))
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasRootCauseMessage("simulated todo failure");

        assertThat(countRecord(eventId)).isZero();
        assertThat(countTodo(sourceId)).isZero();
        assertThat(countAudit(eventId)).isZero();

        FAIL_SOURCE_ID.set(null);
        publish(nodeId, eventId, "ACTIVE", "DEREGISTERED", 2, operatorId);

        assertThat(countRecord(eventId)).isEqualTo(1);
        assertThat(countTodo(sourceId)).isEqualTo(1);
        assertThat(countAudit(eventId)).isEqualTo(1);
    }

    @Test
    @DisplayName("非目标状态、人数为 0、operatorId 非法的事件跳过且不写消费记录与待办")
    void skipsFilteredEvents() {
        long nodeId = randomNodeId();
        String activeEventId = "it-skip-active-" + UUID.randomUUID();
        String zeroEventId = "it-skip-zero-" + UUID.randomUUID();
        String invalidOpEventId = "it-skip-op-" + UUID.randomUUID();

        publish(nodeId, activeEventId, "PENDING", "ACTIVE", 3, operatorId);
        publish(nodeId, zeroEventId, "ACTIVE", "DEREGISTERED", 0, operatorId);
        publish(nodeId, invalidOpEventId, "ACTIVE", "DEREGISTERED", 3, 0L);

        assertThat(countRecord(activeEventId)).isZero();
        assertThat(countRecord(zeroEventId)).isZero();
        assertThat(countRecord(invalidOpEventId)).isZero();
        assertThat(countTodo(sourceId(nodeId, activeEventId))).isZero();
        assertThat(countTodo(sourceId(nodeId, zeroEventId))).isZero();
        assertThat(countTodo(sourceId(nodeId, invalidOpEventId))).isZero();
    }

    private void publish(long nodeId, String eventId, String fromState, String toState, int affectedUsers,
            Long operator) {
        eventPublisher.publishEvent(new OrgLifecycleChangedEvent(eventId, Instant.now(), nodeId,
                fromState, toState, "IT 注销原因", affectedUsers, 888L, operator));
    }

    private static String sourceId(long nodeId, String eventId) {
        return "org:" + nodeId + ":" + eventId;
    }

    private static long randomNodeId() {
        return 920000L + Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 70000L);
    }

    private int countRecord(String eventId) {
        Integer count = jdbc.queryForObject(
                "select count(*) from eaio_portal.event_consume_record where event_id = ?",
                Integer.class, eventId);
        return count == null ? 0 : count;
    }

    private int countTodo(String sourceId) {
        Integer count = jdbc.queryForObject(
                "select count(*) from eaio_oa.todo where source_id = ? and deleted = false",
                Integer.class, sourceId);
        return count == null ? 0 : count;
    }

    private int countAudit(String eventId) {
        Integer count = jdbc.queryForObject(
                "select count(*) from eaio_audit.audit_event where module = 'portal' and object_id = ? "
                        + "and action = 'CREATE'",
                Integer.class, eventId);
        return count == null ? 0 : count;
    }
}
