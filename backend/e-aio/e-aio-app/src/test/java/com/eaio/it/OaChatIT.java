package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.eaio.common.exception.BusinessException;
import com.eaio.oa.api.dto.ChatMessageDTO;
import com.eaio.oa.message.ChatService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OaChatIT extends IntegrationTestBase {

    private static final long FALLBACK_OTHER_USER_ID = 930101L;

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ChatService chatService;

    @Test
    @DisplayName("单聊并发创建只产生一个会话且双方均为成员")
    void concurrentSingleConversationIsUnique() throws Exception {
        long adminId = adminId();
        long otherId = ensureOtherUser();
        String singleKey = Math.min(adminId, otherId) + ":" + Math.max(adminId, otherId);

        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<Long>> futures = IntStream.range(0, 4)
                    .mapToObj(i -> pool.submit(() -> chatService.getOrCreateSingleConversation(adminId, otherId)))
                    .toList();
            List<Long> ids = futures.stream().map(future -> {
                try {
                    return future.get();
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
            }).toList();
            assertThat(ids.stream().collect(Collectors.toSet())).hasSize(1);
        } finally {
            pool.shutdown();
        }

        Integer conversationCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM eaio_oa.chat_conversation WHERE single_key = ? AND deleted = FALSE",
                Integer.class, singleKey);
        assertThat(conversationCount).isOne();
        Long conversationId = jdbc.queryForObject(
                "SELECT id FROM eaio_oa.chat_conversation WHERE single_key = ? AND deleted = FALSE",
                Long.class, singleKey);
        Integer memberCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM eaio_oa.chat_member WHERE conversation_id = ? AND deleted = FALSE",
                Integer.class, conversationId);
        assertThat(memberCount).isEqualTo(2);
    }

    @Test
    @DisplayName("建群、发消息、分页、未读、已读、clientMsgId 幂等与非成员拒绝")
    void groupSendPageUnreadAndIdempotency() throws IOException {
        long adminId = adminId();
        long otherId = ensureOtherUser();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String groupName = "IT群-" + suffix;

        JsonNode created = postJson("/api/oa/message/CreateGroup",
                "{\"name\":\"" + groupName + "\",\"memberIds\":[" + otherId + "]}");
        assertThat(created.path("code").asInt()).isZero();
        long groupId = created.path("data").path("id").asLong();
        assertThat(created.path("data").path("displayName").asText()).isEqualTo(groupName);
        assertThat(created.path("data").path("ownerId").asLong()).isEqualTo(adminId);

        assertThatThrownBy(() -> chatService.listMessages(groupId, 999999999L, null, 50))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(26063));
        assertThatThrownBy(() -> chatService.sendMessage(groupId, 999999999L, "hack"))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo(26063));

        String clientMsgId = "it-cid-" + suffix;
        String sendBody = "{\"conversationId\":" + groupId + ",\"content\":\"admin-1\",\"clientMsgId\":\""
                + clientMsgId + "\"}";
        JsonNode first = postJson("/api/oa/message/Send", sendBody);
        JsonNode second = postJson("/api/oa/message/Send", sendBody);
        assertThat(first.path("code").asInt()).isZero();
        assertThat(second.path("code").asInt()).isZero();
        assertThat(first.path("data").path("id").asLong())
                .isEqualTo(second.path("data").path("id").asLong());

        for (int i = 1; i <= 3; i++) {
            chatService.sendMessage(groupId, otherId, "other-" + i);
        }

        JsonNode conversations = postJson("/api/oa/message/GetConversations", "{}");
        assertThat(conversations.path("code").asInt()).isZero();
        JsonNode groupNode = findConversation(conversations.path("data"), groupId);
        assertThat(groupNode).isNotNull();
        assertThat(groupNode.path("unreadCount").asInt()).isEqualTo(3);
        assertThat(groupNode.path("lastMessage").asText()).startsWith("other-");

        JsonNode pageRest = postJson("/api/oa/message/GetMessages",
                "{\"conversationId\":" + groupId + ",\"limit\":2}");
        assertThat(pageRest.path("code").asInt()).isZero();
        assertThat(pageRest.path("data")).hasSize(2);
        assertThat(pageRest.path("data").get(0).path("id").asLong())
                .isLessThan(pageRest.path("data").get(1).path("id").asLong());

        List<ChatMessageDTO> pageOne = chatService.listMessages(groupId, adminId, null, 2);
        assertThat(pageOne).hasSize(2);
        List<ChatMessageDTO> pageTwo =
                chatService.listMessages(groupId, adminId, pageOne.get(0).id(), 2);
        assertThat(pageTwo).hasSize(2);
        assertThat(pageTwo.get(1).id()).isLessThan(pageOne.get(0).id());

        JsonNode read = postJson("/api/oa/message/MarkRead",
                "{\"conversationId\":" + groupId + "}");
        assertThat(read.path("code").asInt()).isZero();
        JsonNode afterRead = postJson("/api/oa/message/GetConversations", "{}");
        assertThat(findConversation(afterRead.path("data"), groupId).path("unreadCount").asInt()).isZero();

        Integer clientRows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM eaio_oa.chat_message WHERE sender_id = ? AND client_msg_id = ? AND deleted = FALSE",
                Integer.class, adminId, clientMsgId);
        assertThat(clientRows).isOne();
    }

    @Test
    @DisplayName("单聊端点：自己拒绝、目标不存在拒绝、已有会话幂等返回")
    void singleConversationRestValidation() throws IOException {
        long adminId = adminId();
        long otherId = ensureOtherUser();

        JsonNode self = postJson("/api/oa/message/GetOrCreateSingle",
                "{\"targetUserId\":" + adminId + "}");
        assertThat(self.path("code").asInt()).isEqualTo(26064);

        JsonNode missing = postJson("/api/oa/message/GetOrCreateSingle",
                "{\"targetUserId\":999999999}");
        assertThat(missing.path("code").asInt()).isEqualTo(26065);

        JsonNode first = postJson("/api/oa/message/GetOrCreateSingle",
                "{\"targetUserId\":" + otherId + "}");
        assertThat(first.path("code").asInt()).isZero();
        long conversationId = first.path("data").path("id").asLong();
        JsonNode second = postJson("/api/oa/message/GetOrCreateSingle",
                "{\"targetUserId\":" + otherId + "}");
        assertThat(second.path("data").path("id").asLong()).isEqualTo(conversationId);
    }

    private JsonNode findConversation(JsonNode array, long conversationId) {
        for (JsonNode node : array) {
            if (node.path("id").asLong() == conversationId) {
                return node;
            }
        }
        return null;
    }

    private long adminId() {
        return jdbc.queryForObject(
                "SELECT id FROM eaio_iam.sys_user WHERE super_admin = true AND deleted = false ORDER BY id LIMIT 1",
                Long.class);
    }

    private long ensureOtherUser() {
        List<Long> existing = jdbc.queryForList(
                "SELECT id FROM eaio_iam.sys_user WHERE deleted = false AND super_admin = false "
                        + "ORDER BY id LIMIT 1",
                Long.class);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        jdbc.update("INSERT INTO eaio_iam.sys_user (id, username, nickname, status, user_type, source, "
                + "super_admin, created_at, version, deleted) VALUES (?, ?, ?, 'ACTIVE', 'PERSON', 'LOCAL', "
                + "false, now(), 0, false) ON CONFLICT DO NOTHING",
                FALLBACK_OTHER_USER_ID, "oa-chat-it-user", "OA聊天IT");
        return FALLBACK_OTHER_USER_ID;
    }

    private JsonNode postJson(String path, String body) throws IOException {
        String response = RestClient.create("http://localhost:" + port)
                .post().uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .body(body)
                .retrieve().body(String.class);
        return new ObjectMapper().readTree(response);
    }
}
