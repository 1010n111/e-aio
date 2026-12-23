package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.sql.DataSource;

import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.mdm.api.MaintainScope;
import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdTypeApi;
import com.eaio.mdm.api.MdVisibility;
import com.eaio.mdm.api.dto.MasterDataCreateCmd;
import com.eaio.mdm.api.dto.MasterDataDTO;
import com.eaio.mdm.api.dto.MdTypeDTO;
import com.eaio.mdm.api.dto.MdTypeSaveCmd;
import com.eaio.mdm.api.events.MasterDataChangedEvent;
import com.eaio.mdm.application.instance.MdmInstanceService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(MdmEventIT.ConsumerConfig.class)
class MdmEventIT extends IntegrationTestBase {

    @Autowired
    private MdmInstanceService instanceService;

    @Autowired
    private MdTypeApi typeApi;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private IdempotentConsumer consumer;

    @TestConfiguration
    static class ConsumerConfig {

        @Bean
        IdempotentConsumer idempotentConsumer() {
            return new IdempotentConsumer();
        }
    }

    static class IdempotentConsumer {

        private final Set<String> consumed = ConcurrentHashMap.newKeySet();
        private final Map<String, Integer> businessEffects = new ConcurrentHashMap<>();

        @EventListener
        void on(MasterDataChangedEvent event) {
            if (consumed.add(event.eventId())) {
                businessEffects.put(event.eventId(), 1);
            }
        }

        boolean consumed(String eventId) {
            return consumed.contains(eventId);
        }

        int effects(String eventId) {
            return businessEffects.getOrDefault(eventId, 0);
        }
    }

    @Test
    @DisplayName("草稿不发事件；提交与停用同事务写 outbox 与 change_feed，事件载荷含完整字段")
    void effectiveChangesWriteOutboxAndFeed() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        String suffix = Long.toString(System.nanoTime());
        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put("subject_type", "ASSET");
        attrs.put("direction", "DEBIT");
        MasterDataDTO created = withTenant(null, () -> instanceService.create(new MasterDataCreateCmd(
                "account_subject", "EV" + suffix, "事件科目" + suffix, null, MdVisibility.GLOBAL, attrs, "it")));
        assertThat(countOutbox(jdbc, created.id())).isZero();
        assertThat(countFeed(jdbc, created.id())).isZero();

        MDC.put("traceId", "it-trace-" + suffix);
        MasterDataDTO submitted;
        try {
            submitted = withTenant(null, () -> instanceService.submit(created.id(), "提交生效"));
        } finally {
            MDC.remove("traceId");
        }
        assertThat(submitted.status()).isEqualTo(MdInstanceStatus.ACTIVE);
        Long logId = jdbc.queryForObject("select max(id) from eaio_mdm.md_change_log where instance_id = ?",
                Long.class, created.id());
        assertThat(countOutbox(jdbc, created.id())).isEqualTo(1);
        assertThat(countFeed(jdbc, created.id())).isEqualTo(1);
        String eventId = "mdm-changed:" + created.id() + ":" + logId;
        Map<String, Object> outbox = jdbc.queryForMap(
                "select event_id, event_type, aggregate_type, aggregate_id, status, attempts, payload_json::text as payload"
                        + " from eaio_mdm.md_outbox where event_id = ?", eventId);
        assertThat(outbox.get("event_type")).isEqualTo("MasterDataChangedEvent");
        assertThat(outbox.get("aggregate_type")).isEqualTo("MD_INSTANCE");
        assertThat(((Number) outbox.get("aggregate_id")).longValue()).isEqualTo(created.id());
        assertThat(outbox.get("status")).isIn("PENDING", "DELIVERED");
        assertThat(((Number) outbox.get("attempts")).intValue()).isZero();
        Map<String, Object> payload = JsonUtils.toMap((String) outbox.get("payload"));
        assertThat(payload).containsEntry("eventId", eventId)
                .containsEntry("typeCode", "account_subject")
                .containsEntry("code", "EV" + suffix)
                .containsEntry("operation", "CREATE")
                .containsEntry("traceId", "it-trace-" + suffix);
        assertThat(((Number) payload.get("instanceId")).longValue()).isEqualTo(created.id());
        assertThat(((Number) payload.get("version")).intValue()).isEqualTo(1);
        assertThat(payload.get("mergedIntoId")).isNull();
        assertThat(payload).doesNotContainKey("attrs");

        Map<String, Object> feed = jdbc.queryForMap(
                "select event_id, type_code, instance_id, code, operation, org_id, payload_json::text as payload"
                        + " from eaio_mdm.md_change_feed where event_id = ?", eventId);
        assertThat(feed.get("type_code")).isEqualTo("account_subject");
        assertThat(((Number) feed.get("instance_id")).longValue()).isEqualTo(created.id());
        assertThat(feed.get("code")).isEqualTo("EV" + suffix);
        assertThat(feed.get("operation")).isEqualTo("CREATE");
        assertThat(feed.get("org_id")).isNull();
        assertThat(JsonUtils.toMap((String) feed.get("payload"))).isEqualTo(payload);

        MasterDataDTO disabled = withTenant(null, () -> instanceService.disable(created.id(), "停用"));
        assertThat(disabled.status()).isEqualTo(MdInstanceStatus.DISABLED);
        assertThat(countOutbox(jdbc, created.id())).isEqualTo(2);
        assertThat(countFeed(jdbc, created.id())).isEqualTo(2);
        Map<String, Object> lastFeed = jdbc.queryForMap(
                "select event_id, operation, payload_json::text as payload from eaio_mdm.md_change_feed"
                        + " where instance_id = ? order by id desc limit 1", created.id());
        assertThat(lastFeed.get("operation")).isEqualTo("DISABLE");
        assertThat(((Number) JsonUtils.toMap((String) lastFeed.get("payload")).get("version")).intValue())
                .isEqualTo(2);

        MasterDataDTO draft = withTenant(null, () -> instanceService.create(new MasterDataCreateCmd(
                "account_subject", "ED" + suffix, "删除草稿" + suffix, null, MdVisibility.GLOBAL, attrs, "it")));
        withTenant(null, () -> {
            instanceService.delete(draft.id());
            return null;
        });
        assertThat(countOutbox(jdbc, draft.id())).isZero();
        assertThat(countFeed(jdbc, draft.id())).isZero();
    }

    @Test
    @DisplayName("类型创建与更新写 MasterDataTypeChangedEvent，编码不可重复且版本递增")
    void typeChangesWriteTypeOutboxOnly() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        String typeCode = "evt" + Long.toString(System.nanoTime());
        withTenant(null, () -> typeApi.saveType(new MdTypeSaveCmd(null, typeCode, "事件类型一", null,
                MaintainScope.GLOBAL, false, false, null, false)));
        MdTypeDTO created = withTenant(null, () -> typeApi.getType(typeCode)).orElseThrow();
        assertThat(created.version()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from eaio_mdm.md_outbox"
                + " where aggregate_type = 'MD_TYPE' and payload_json->>'typeCode' = ?", Integer.class, typeCode))
                .isEqualTo(1);
        String firstEvent = jdbc.queryForObject("select event_id from eaio_mdm.md_outbox"
                + " where aggregate_type = 'MD_TYPE' and payload_json->>'typeCode' = ?", String.class, typeCode);
        assertThat(firstEvent).isEqualTo("mdm-type:" + typeCode + ":0");

        withTenant(null, () -> typeApi.saveType(new MdTypeSaveCmd(created.id(), typeCode, "事件类型二", "更新",
                MaintainScope.GLOBAL, false, false, null, false)));
        assertThat(jdbc.queryForObject("select count(*) from eaio_mdm.md_outbox"
                + " where aggregate_type = 'MD_TYPE' and payload_json->>'typeCode' = ?", Integer.class, typeCode))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from eaio_mdm.md_outbox"
                + " where aggregate_type = 'MD_TYPE' and event_id = ? and payload_json->>'changeType' = 'TYPE_UPDATED'",
                Integer.class, "mdm-type:" + typeCode + ":1")).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from eaio_mdm.md_change_feed"
                + " where type_code = ?", Integer.class, typeCode)).isZero();
    }

    private int countOutbox(JdbcTemplate jdbc, long instanceId) {
        return jdbc.queryForObject("select count(*) from eaio_mdm.md_outbox"
                + " where aggregate_type = 'MD_INSTANCE' and aggregate_id = ?", Integer.class, instanceId);
    }

    private int countFeed(JdbcTemplate jdbc, long instanceId) {
        return jdbc.queryForObject("select count(*) from eaio_mdm.md_change_feed where instance_id = ?",
                Integer.class, instanceId);
    }

    @Test
    @DisplayName("同一实例事件重复投递时消费者按 eventId 幂等，仅产生一次业务效果")
    void duplicateEventIsIdempotentForConsumer() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        String suffix = Long.toString(System.nanoTime());
        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put("subject_type", "ASSET");
        attrs.put("direction", "DEBIT");
        MasterDataDTO created = withTenant(null, () -> instanceService.create(new MasterDataCreateCmd(
                "account_subject", "ID" + suffix, "幂等科目" + suffix, null, MdVisibility.GLOBAL, attrs, "it")));
        withTenant(null, () -> instanceService.submit(created.id(), "生效"));
        String payload = jdbc.queryForObject("select payload_json::text from eaio_mdm.md_outbox"
                + " where aggregate_type = 'MD_INSTANCE' and aggregate_id = ?", String.class, created.id());
        MasterDataChangedEvent event = JsonUtils.fromJson(payload, MasterDataChangedEvent.class);

        applicationEventPublisher.publishEvent(event);
        applicationEventPublisher.publishEvent(event);

        assertThat(consumer.consumed(event.eventId())).isTrue();
        assertThat(consumer.effects(event.eventId())).isEqualTo(1);
        assertThat(event.instanceId()).isEqualTo(created.id());
        assertThat(event.operation().name()).isEqualTo("CREATE");
    }

    private <T> T withTenant(Long orgId, java.util.function.Supplier<T> action) {
        TenantContextHolder.set(new TenantContext(1L, "admin", orgId, "/", true, "it", 0));
        try {
            return action.get();
        } finally {
            TenantContextHolder.clear();
        }
    }
}
