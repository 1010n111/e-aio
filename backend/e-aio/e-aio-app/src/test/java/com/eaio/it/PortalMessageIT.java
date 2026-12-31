package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.portal.api.PortalErrorCode;
import com.eaio.portal.api.dto.MessageQuery;
import com.eaio.portal.api.dto.NotifySendCmd;
import com.eaio.portal.message.MessageService;
import com.eaio.portal.message.UnreadCountResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

@SpringBootTest
class PortalMessageIT extends IntegrationTestBase {

    @Autowired
    private DataSource dataSource;
    @Autowired
    private MessageService messageService;
    @Autowired
    private IdGenerator idGenerator;

    private JdbcTemplate jdbc;
    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> messageIds = new ArrayList<>();
    private String keyPrefix;

    @BeforeEach
    void setUp() {
        jdbc = new JdbcTemplate(dataSource);
        OaItSupport.ensureAdmin(jdbc);
        keyPrefix = "it-portal-msg-" + UUID.randomUUID();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        for (Long messageId : messageIds) {
            jdbc.update("delete from eaio_portal.message_recipient where message_id = ?", messageId);
            jdbc.update("delete from eaio_portal.message where id = ?", messageId);
        }
        for (Long userId : userIds) {
            jdbc.update("delete from eaio_iam.sys_user where id = ?", userId);
        }
        userIds.clear();
        messageIds.clear();
    }

    private long createUser(String suffix) {
        long id = idGenerator.nextId();
        jdbc.update("INSERT INTO eaio_iam.sys_user (id, username, nickname, status, user_type, source, "
                + "super_admin, created_at, version, deleted) VALUES (?, ?, ?, 'ACTIVE', 'PERSON', 'LOCAL', "
                + "false, now(), 0, false)", id, keyPrefix + "-" + suffix, "IT " + suffix);
        userIds.add(id);
        return id;
    }

    private long send(long senderId, List<Long> receivers, String key, Instant expireAt) {
        NotifySendCmd cmd = new NotifySendCmd("SYSTEM", "SITE", null, "系统通知标题", "通知正文".repeat(100),
                null, receivers, List.of(receivers.get(0)), null, "IT", 42L, "/portal/message",
                "HIGH", key, null);
        long id = messageService.send(senderId, "IT 发送人", cmd, expireAt);
        messageIds.add(id);
        return id;
    }

    @Test
    @DisplayName("消息发送、幂等、分页、已读、未读数与软删仅作用于本人收件人")
    void sendReadAndDeleteFlow() {
        long u1 = createUser("u1");
        long u2 = createUser("u2");
        String key = keyPrefix + "-idem";

        long messageId = send(0L, List.of(u1, u2, u1), key, null);
        long repeatedId = send(0L, List.of(u1, u2), key, null);
        assertThat(repeatedId).isEqualTo(messageId);
        assertThat(jdbc.queryForObject(
                "select count(1) from eaio_portal.message where idempotency_key = ?", Integer.class, key))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "select count(1) from eaio_portal.message_recipient where message_id = ?", Integer.class, messageId))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "select mentioned from eaio_portal.message_recipient where message_id = ? and user_id = ?",
                Boolean.class, messageId, u1)).isTrue();

        var page = messageService.getPage(u1, new MessageQuery("SYSTEM", "UNREAD", "通知", 1, 20));
        assertThat(page.getTotal()).isEqualTo(1L);
        assertThat(page.getRecords().get(0).content().length()).isLessThanOrEqualTo(200);
        assertThat(messageService.get(u1, messageId).content()).hasSizeGreaterThan(200);
        assertThat(jdbc.queryForObject(
                "select read from eaio_portal.message_recipient where message_id = ? and user_id = ?",
                Boolean.class, messageId, u1)).isFalse();

        messageService.read(u1, messageId);
        messageService.read(u1, messageId);
        messageService.readAll(u1, "SYSTEM");
        UnreadCountResult counts = messageService.getUnreadCount(u1);
        assertThat(counts.total()).isEqualTo(0L);
        assertThat(messageService.getUnreadCount(u2).total()).isEqualTo(1L);

        messageService.delete(u1, messageId);
        assertThat(jdbc.queryForObject(
                "select deleted from eaio_portal.message_recipient where message_id = ? and user_id = ?",
                Boolean.class, messageId, u1)).isTrue();
        assertThat(jdbc.queryForObject(
                "select deleted from eaio_portal.message where id = ?", Boolean.class, messageId)).isFalse();
        assertThat(messageService.getPage(u1, new MessageQuery(null, null, null, 1, 20)).getTotal()).isZero();
        assertThat(messageService.getPage(u2, new MessageQuery(null, null, null, 1, 20)).getTotal()).isEqualTo(1L);
    }

    @Test
    @DisplayName("过期消息隐藏、越权访问与不存在消息返回对应错误码")
    void expiryAndAccessErrors() {
        long u1 = createUser("u1");
        long u2 = createUser("u2");
        long expiredId = send(0L, List.of(u1), keyPrefix + "-expired", Instant.now().minusSeconds(60));

        assertThatThrownBy(() -> messageService.get(u1, expiredId))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.MESSAGE_EXPIRED.getCode());
        assertThat(messageService.getPage(u1, new MessageQuery(null, null, null, 1, 20)).getTotal()).isZero();
        assertThat(messageService.getUnreadCount(u1).total()).isZero();

        long activeId = send(0L, List.of(u1), keyPrefix + "-active", null);
        assertThatThrownBy(() -> messageService.get(u2, activeId))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.MESSAGE_ACCESS_DENIED.getCode());
        assertThatThrownBy(() -> messageService.get(u1, idGenerator.nextId()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.MESSAGE_NOT_FOUND.getCode());
    }

    @Test
    @DisplayName("已读回执仅发送者或具备回执权限者可见")
    void receiptsAuthorization() {
        long sender = createUser("sender");
        long receiver = createUser("receiver");
        long messageId = send(sender, List.of(receiver), keyPrefix + "-receipt", null);
        messageService.read(receiver, messageId);

        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p", List.of()));
        assertThatThrownBy(() -> messageService.getReceipts(receiver, messageId, 1, 20))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.MESSAGE_ACCESS_DENIED.getCode());

        var asSender = messageService.getReceipts(sender, messageId, 1, 20);
        assertThat(asSender.getTotal()).isEqualTo(1L);
        assertThat(asSender.getRecords().get(0).userId()).isEqualTo(receiver);
        assertThat(asSender.getRecords().get(0).read()).isTrue();
        assertThat(asSender.getRecords().get(0).userName()).contains("IT receiver");

        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p",
                List.of(new SimpleGrantedAuthority("portal:message:receipt"))));
        assertThat(messageService.getReceipts(receiver, messageId, 1, 20).getTotal()).isEqualTo(1L);
    }
}
