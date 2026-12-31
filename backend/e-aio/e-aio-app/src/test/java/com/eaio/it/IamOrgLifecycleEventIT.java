package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import javax.sql.DataSource;

import com.eaio.iam.api.OrgLifecycleApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.api.events.OrgLifecycleChangedEvent;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.application.event.OutboxPublisher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class IamOrgLifecycleEventIT extends IntegrationTestBase {

    private static final Map<String, OrgLifecycleChangedEvent> RECEIVED = new ConcurrentHashMap<>();

    @TestConfiguration
    static class LifecycleListenerConfig {

        @Bean
        LifecycleProbe lifecycleProbe() {
            return new LifecycleProbe();
        }
    }

    static class LifecycleProbe {

        @EventListener
        void onOrgLifecycleChanged(OrgLifecycleChangedEvent event) {
            RECEIVED.put(event.eventId(), event);
        }
    }

    @Autowired
    private OrgLifecycleApi orgLifecycleApi;

    @Autowired
    private OutboxPublisher outboxPublisher;

    @Autowired
    private DataSource dataSource;

    private JdbcTemplate jdbc;
    private long orgId;
    private long userId;

    @BeforeEach
    void setUp() {
        RECEIVED.clear();
        jdbc = new JdbcTemplate(dataSource);
        orgId = 910000L + Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 80000L);
        userId = orgId + 10_000_000L;
        jdbc.update("insert into eaio_iam.org_node(id, code, name, node_type, parent_id, path, level,"
                + " lifecycle, created_at, version, deleted)"
                + " values (?, ?, 'IT生命周期组织', 'GROUP', null, ?, 0, 'ACTIVE', now(), 0, false)",
                orgId, "IT_ORG_LC_" + orgId, "/" + orgId + "/");
        jdbc.update("insert into eaio_iam.org_node_path(ancestor_id, descendant_id, depth)"
                + " values (?, ?, 0)", orgId, orgId);
        jdbc.update("insert into eaio_iam.sys_user(id, username, nickname, status, created_at, version, deleted)"
                + " values (?, ?, 'IT生命周期用户', 'ACTIVE', now(), 0, false)",
                userId, "it_lc_" + orgId);
        jdbc.update("insert into eaio_iam.user_org(id, user_id, org_id, is_primary, status, created_at,"
                + " version, deleted) values (?, ?, ?, true, 'ACTIVE', now(), 0, false)",
                userId + 1, userId, orgId);
        TenantContextHolder.set(new TenantContext(userId, "admin", orgId, "/" + orgId + "/", true, "it", 0));
    }

    @AfterEach
    void clearContext() {
        TenantContextHolder.clear();
    }

    @Test
    @DisplayName("注销事务同写 outbox，中继后类型化事件被 @EventListener 收到且字段完整、行置 PUBLISHED")
    void deregisterPublishesTypedEventAfterRelay() throws Exception {
        orgLifecycleApi.transition(orgId, "DEREGISTERED", "IT 强制注销");
        outboxPublisher.pollOnce();

        OrgLifecycleChangedEvent event = awaitEvent(orgId, "DEREGISTERED");
        assertThat(event.eventId()).isNotBlank();
        assertThat(event.occurredAt()).isNotNull();
        assertThat(event.nodeId()).isEqualTo(orgId);
        assertThat(event.fromState()).isEqualTo("ACTIVE");
        assertThat(event.toState()).isEqualTo("DEREGISTERED");
        assertThat(event.reason()).isEqualTo("IT 强制注销");
        assertThat(event.affectedUserCount()).isEqualTo(1);
        assertThat(event.handoverToOrgId()).isNull();
        assertThat(event.operatorId()).isEqualTo(userId);

        Map<String, Object> row = jdbc.queryForMap(
                "select status, event_type, operator_id from eaio_iam.event_outbox where event_id = ?",
                event.eventId());
        assertThat(row.get("status")).isEqualTo("PUBLISHED");
        assertThat(row.get("event_type")).isEqualTo("OrgLifecycleChangedEvent");
        assertThat(((Number) row.get("operator_id")).longValue()).isEqualTo(userId);
    }

    @Test
    @DisplayName("归档流转同样中继类型化事件，affectedUserCount 为 0")
    void archivePublishesTypedEventAfterRelay() throws Exception {
        orgLifecycleApi.transition(orgId, "DEREGISTERED", "IT 强制注销");
        outboxPublisher.pollOnce();
        awaitEvent(orgId, "DEREGISTERED");

        orgLifecycleApi.transition(orgId, "ARCHIVED", "IT 归档");
        outboxPublisher.pollOnce();

        OrgLifecycleChangedEvent event = awaitEvent(orgId, "ARCHIVED");
        assertThat(event.fromState()).isEqualTo("DEREGISTERED");
        assertThat(event.toState()).isEqualTo("ARCHIVED");
        assertThat(event.affectedUserCount()).isZero();
        assertThat(event.handoverToOrgId()).isNull();
        assertThat(event.operatorId()).isEqualTo(userId);
        assertThat(event.occurredAt()).isNotNull();
    }

    private OrgLifecycleChangedEvent awaitEvent(long nodeId, String toState) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 10_000L;
        while (System.currentTimeMillis() < deadline) {
            for (OrgLifecycleChangedEvent event : RECEIVED.values()) {
                if (event.nodeId() == nodeId && toState.equals(event.toState())) {
                    return event;
                }
            }
            Thread.sleep(100L);
        }
        throw new AssertionError("超时未收到组织生命周期事件 nodeId=" + nodeId + " toState=" + toState);
    }
}
