package com.eaio.iam.application.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.api.events.OrgLifecycleChangedEvent;
import com.eaio.iam.application.event.OutboxPublisher;
import com.eaio.iam.application.event.OutboxWriter;
import com.eaio.iam.infrastructure.persistence.entity.AccessGrant;
import com.eaio.iam.infrastructure.persistence.entity.AuthSession;
import com.eaio.iam.infrastructure.persistence.entity.EventOutbox;
import com.eaio.iam.infrastructure.persistence.entity.OrgNode;
import com.eaio.iam.infrastructure.persistence.entity.UserOrg;
import com.eaio.iam.infrastructure.persistence.entity.UserRole;
import com.eaio.iam.infrastructure.persistence.mapper.AccessGrantMapper;
import com.eaio.iam.infrastructure.persistence.mapper.AuthSessionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.EventOutboxMapper;
import com.eaio.iam.infrastructure.persistence.mapper.OrgLifecycleLogMapper;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodePathMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserOrgMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserRoleMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.event.EventListener;

class OrgLifecycleEventRelayTest {

    static class LifecycleListener {

        private final List<OrgLifecycleChangedEvent> events = new CopyOnWriteArrayList<>();

        @EventListener
        void onOrgLifecycleChanged(OrgLifecycleChangedEvent event) {
            events.add(event);
        }
    }

    private OrgNodeMapper nodeMapper;
    private OrgNodePathMapper pathMapper;
    private OrgLifecycleLogMapper lifecycleLogMapper;
    private UserOrgMapper userOrgMapper;
    private UserRoleMapper userRoleMapper;
    private AuthSessionMapper sessionMapper;
    private AccessGrantMapper accessGrantMapper;
    private EventOutboxMapper outboxMapper;
    private IdGenerator idGenerator;
    private TenantCtxProvider tenantCtxProvider;
    private List<EventOutbox> outboxRows;
    private AnnotationConfigApplicationContext springContext;
    private LifecycleListener listener;
    private OutboxPublisher outboxPublisher;
    private OrgServiceImpl orgService;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        for (Class<?> entity : List.of(OrgNode.class, UserOrg.class, UserRole.class, AuthSession.class,
                AccessGrant.class, EventOutbox.class)) {
            TableInfoHelper.initTableInfo(assistant, entity);
        }
    }

    @BeforeEach
    void setUp() {
        nodeMapper = mock(OrgNodeMapper.class);
        pathMapper = mock(OrgNodePathMapper.class);
        lifecycleLogMapper = mock(OrgLifecycleLogMapper.class);
        userOrgMapper = mock(UserOrgMapper.class);
        userRoleMapper = mock(UserRoleMapper.class);
        sessionMapper = mock(AuthSessionMapper.class);
        accessGrantMapper = mock(AccessGrantMapper.class);
        outboxMapper = mock(EventOutboxMapper.class);
        idGenerator = mock(IdGenerator.class);
        tenantCtxProvider = mock(TenantCtxProvider.class);

        outboxRows = new ArrayList<>();
        when(idGenerator.nextId()).thenReturn(9001L);
        when(outboxMapper.insert(any(EventOutbox.class))).thenAnswer(invocation -> {
            EventOutbox row = invocation.getArgument(0);
            row.setId(9001L);
            outboxRows.add(row);
            return 1;
        });
        when(outboxMapper.selectList(any())).thenAnswer(invocation -> new ArrayList<>(outboxRows));
        when(outboxMapper.update(any(), any())).thenReturn(1);

        springContext = new AnnotationConfigApplicationContext();
        springContext.register(LifecycleListener.class);
        springContext.refresh();
        listener = springContext.getBean(LifecycleListener.class);

        OutboxWriter outboxWriter = new OutboxWriter(outboxMapper, idGenerator);
        outboxPublisher = new OutboxPublisher(outboxMapper, springContext);
        orgService = new OrgServiceImpl(nodeMapper, pathMapper, lifecycleLogMapper, userOrgMapper,
                userRoleMapper, sessionMapper, accessGrantMapper, outboxWriter, idGenerator, tenantCtxProvider);

        TenantContext tenant = new TenantContext(7001L, "admin", 1001L, "/1/1001/", true, "it", 0);
        when(tenantCtxProvider.current()).thenReturn(Optional.of(tenant));
        when(tenantCtxProvider.currentOrgId()).thenReturn(Optional.of(1001L));

        OrgNode node = new OrgNode();
        node.setId(1001L);
        node.setCode("IT_ORG_1");
        node.setName("测试组织");
        node.setNodeType("GROUP");
        node.setPath("/1/1001/");
        node.setLevel(0);
        node.setLifecycle("ACTIVE");
        when(nodeMapper.selectById(1001L)).thenReturn(node);
        when(nodeMapper.selectList(any())).thenReturn(List.of());
    }

    @AfterEach
    void closeContext() {
        springContext.close();
    }

    @Test
    @DisplayName("注销事务写完整 payload，中继后 @EventListener 收到字段完整的类型化事件")
    void deregisterRelaysTypedEventWithCompleteFields() {
        when(userOrgMapper.selectCount(any())).thenReturn(3L);

        orgService.transition(1001L, "DEREGISTERED", "强制注销");

        assertThat(outboxRows).hasSize(1);
        EventOutbox row = outboxRows.get(0);
        assertThat(row.getEventType()).isEqualTo("OrgLifecycleChangedEvent");
        OrgLifecycleChangedEvent payload = JsonUtils.fromJson(row.getPayloadJson(), OrgLifecycleChangedEvent.class);
        assertThat(payload.eventId()).isEqualTo(row.getEventId());
        assertThat(payload.occurredAt()).isNotNull();
        assertThat(payload.operatorId()).isEqualTo(7001L);
        assertThat(payload.nodeId()).isEqualTo(1001L);
        assertThat(payload.fromState()).isEqualTo("ACTIVE");
        assertThat(payload.toState()).isEqualTo("DEREGISTERED");
        assertThat(payload.reason()).isEqualTo("强制注销");
        assertThat(payload.affectedUserCount()).isEqualTo(3);
        assertThat(payload.handoverToOrgId()).isNull();

        outboxPublisher.pollOnce();

        assertThat(listener.events).hasSize(1);
        OrgLifecycleChangedEvent received = listener.events.get(0);
        assertThat(received).isEqualTo(payload);
        assertThat(received.eventId()).isEqualTo(row.getEventId());
        assertThat(received.operatorId()).isEqualTo(7001L);
        assertThat(received.affectedUserCount()).isEqualTo(3);
        assertThat(received.handoverToOrgId()).isNull();
    }

    @Test
    @DisplayName("归档事务同样中继类型化事件，affectedUserCount 为 0、handoverToOrgId 为 null")
    void archiveRelaysTypedEvent() {
        OrgNode node = nodeMapper.selectById(1001L);
        node.setLifecycle("DEREGISTERED");

        orgService.transition(1001L, "ARCHIVED", "归档清理");

        assertThat(outboxRows).hasSize(1);
        EventOutbox row = outboxRows.get(0);
        assertThat(row.getEventType()).isEqualTo("OrgLifecycleChangedEvent");

        outboxPublisher.pollOnce();

        assertThat(listener.events).hasSize(1);
        OrgLifecycleChangedEvent received = listener.events.get(0);
        assertThat(received.nodeId()).isEqualTo(1001L);
        assertThat(received.fromState()).isEqualTo("DEREGISTERED");
        assertThat(received.toState()).isEqualTo("ARCHIVED");
        assertThat(received.reason()).isEqualTo("归档清理");
        assertThat(received.affectedUserCount()).isZero();
        assertThat(received.handoverToOrgId()).isNull();
        assertThat(received.operatorId()).isEqualTo(7001L);
        assertThat(received.eventId()).isEqualTo(row.getEventId());
        assertThat(received.occurredAt()).isNotNull();
    }
}
