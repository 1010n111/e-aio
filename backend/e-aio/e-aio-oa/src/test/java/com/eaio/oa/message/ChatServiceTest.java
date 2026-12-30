package com.eaio.oa.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.eaio.audit.api.AuditAction;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.ChatMessageDTO;
import com.eaio.oa.api.dto.ConversationDTO;
import com.eaio.oa.support.OaAuditSupport;
import com.eaio.oa.support.OaProperties;
import com.eaio.oa.support.OaRedisLock;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

class ChatServiceTest {

    private ChatConversationMapper conversationMapper;
    private ChatMemberMapper memberMapper;
    private ChatMessageMapper messageMapper;
    private UserApi userApi;
    private IdGenerator idGenerator;
    private OaRedisLock redisLock;
    private OaAuditSupport auditSupport;
    private OaProperties properties;
    private TenantCtxProvider tenantCtxProvider;
    private ChatService service;

    @BeforeEach
    void setUp() {
        conversationMapper = mock(ChatConversationMapper.class);
        memberMapper = mock(ChatMemberMapper.class);
        messageMapper = mock(ChatMessageMapper.class);
        userApi = mock(UserApi.class);
        idGenerator = mock(IdGenerator.class);
        redisLock = mock(OaRedisLock.class);
        auditSupport = mock(OaAuditSupport.class);
        properties = new OaProperties();
        tenantCtxProvider = mock(TenantCtxProvider.class);
        service = new ChatService(conversationMapper, memberMapper, messageMapper, userApi, idGenerator,
                redisLock, auditSupport, properties, tenantCtxProvider);
        when(redisLock.tryLock(any(Duration.class), any(Duration.class), any(String[].class)))
                .thenReturn(Optional.of(() -> {
                }));
        when(userApi.batchGet(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return ids.stream().map(id -> new UserBriefDTO(id, "u" + id, "n" + id, "r" + id, null)).toList();
        });
    }

    @Test
    void singleConversationReusesExistingBySingleKey() {
        ChatConversation existing = conversation(100L, ChatService.TYPE_SINGLE, "1:2", null);
        when(conversationMapper.selectOne(any())).thenReturn(existing);

        long id = service.getOrCreateSingleConversation(1L, 2L);

        assertThat(id).isEqualTo(100L);
        verify(conversationMapper, never()).insert(any(ChatConversation.class));
        verify(memberMapper, never()).insert(any(ChatMember.class));
        verify(redisLock).tryLock(eq(Duration.ofSeconds(5)), eq(Duration.ofSeconds(2)),
                eq("oa"), eq("chat"), eq("single"), eq("1:2"));
    }

    @Test
    void singleConversationCreatesConversationAndTwoMembers() {
        when(conversationMapper.selectOne(any())).thenReturn(null);
        when(idGenerator.nextId()).thenReturn(100L, 101L, 102L);

        long id = service.getOrCreateSingleConversation(1L, 2L);

        assertThat(id).isEqualTo(100L);
        verify(conversationMapper).insert(any(ChatConversation.class));
        verify(memberMapper, times(2)).insert(any(ChatMember.class));
        verify(auditSupport, never()).record(anyLong(), any(), anyString(), any(), any(), anyString(), any());
    }

    @Test
    void singleConversationRejectsSelfChat() {
        assertThatThrownBy(() -> service.getOrCreateSingleConversation(7L, 7L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.CHAT_SINGLE_SELF_FORBIDDEN.getCode());
        verify(conversationMapper, never()).insert(any(ChatConversation.class));
    }

    @Test
    void singleConversationRejectsMissingTarget() {
        when(userApi.batchGet(anyCollection())).thenReturn(List.of(new UserBriefDTO(1L, "u1", "n1", "r1", null)));

        assertThatThrownBy(() -> service.getOrCreateSingleConversation(1L, 99L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.CHAT_MEMBER_INVALID.getCode());
    }

    @Test
    void createGroupValidatesNameAndMemberLimit() {
        assertThatThrownBy(() -> service.createGroup(1L, "  ", List.of(2L)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.CHAT_GROUP_NAME_REQUIRED.getCode());
        String tooLongName = "x".repeat(129);
        assertThatThrownBy(() -> service.createGroup(1L, tooLongName, List.of(2L)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.CHAT_GROUP_NAME_REQUIRED.getCode());

        List<Long> tooMany = new ArrayList<>();
        for (long i = 10; i < 210; i++) {
            tooMany.add(i);
        }
        assertThatThrownBy(() -> service.createGroup(1L, "群", tooMany))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.CHAT_MEMBER_INVALID.getCode());
        verify(userApi, never()).batchGet(anyCollection());
    }

    @Test
    void createGroupRejectsUnknownMember() {
        when(userApi.batchGet(anyCollection()))
                .thenReturn(List.of(new UserBriefDTO(1L, "u1", "n1", "r1", null)));

        assertThatThrownBy(() -> service.createGroup(1L, "研发群", List.of(2L)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.CHAT_MEMBER_INVALID.getCode());
        verify(conversationMapper, never()).insert(any(ChatConversation.class));
    }

    @Test
    void createGroupInsertsOwnerAndMembersAndAudit() {
        when(idGenerator.nextId()).thenReturn(200L, 201L, 202L, 203L);

        long id = service.createGroup(1L, "研发群", List.of(2L, 3L));

        assertThat(id).isEqualTo(200L);
        verify(conversationMapper).insert(any(ChatConversation.class));
        verify(memberMapper, times(3)).insert(any(ChatMember.class));
        verify(auditSupport).record(eq(1L), eq(0L), eq("CHAT_CONVERSATION"), eq(200L),
                eq(AuditAction.CREATE), anyString(), any());
    }

    @Test
    void sendRejectsMissingConversationAndNonMember() {
        when(conversationMapper.selectById(404L)).thenReturn(null);
        assertThatThrownBy(() -> service.send(404L, 1L, "hi", null))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.CHAT_CONVERSATION_NOT_FOUND.getCode());

        ChatConversation conversation = conversation(10L, ChatService.TYPE_GROUP, null, "群");
        when(conversationMapper.selectById(10L)).thenReturn(conversation);
        when(memberMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> service.send(10L, 9L, "hi", null))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.CHAT_NOT_MEMBER.getCode());
    }

    @Test
    void sendValidatesContentLength() {
        ChatConversation conversation = conversation(10L, ChatService.TYPE_GROUP, null, "群");
        when(conversationMapper.selectById(10L)).thenReturn(conversation);
        when(memberMapper.selectOne(any())).thenReturn(member(10L, 1L, ChatService.ROLE_OWNER));

        assertThatThrownBy(() -> service.send(10L, 1L, "  ", null))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.CHAT_MESSAGE_TOO_LONG.getCode());
        assertThatThrownBy(() -> service.send(10L, 1L, "x".repeat(2001), null))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.CHAT_MESSAGE_TOO_LONG.getCode());
        verify(messageMapper, never()).insert(any(ChatMessage.class));
    }

    @Test
    void sendInsertsMessageAndUpdatesConversationAndReadState() {
        ChatConversation conversation = conversation(10L, ChatService.TYPE_GROUP, null, "群");
        when(conversationMapper.selectById(10L)).thenReturn(conversation);
        when(memberMapper.selectOne(any())).thenReturn(member(10L, 1L, ChatService.ROLE_OWNER));
        when(idGenerator.nextId()).thenReturn(300L);

        ChatMessageDTO dto = service.send(10L, 1L, "你好", "cid-1");

        assertThat(dto.id()).isEqualTo(300L);
        assertThat(dto.senderName()).isEqualTo("n1");
        assertThat(dto.contentType()).isEqualTo(ChatService.CONTENT_TEXT);
        verify(messageMapper).insert(any(ChatMessage.class));
        verify(conversationMapper).update(any(), any());
        verify(memberMapper).update(any(), any());
    }

    @Test
    void sendIsIdempotentByClientMsgId() {
        ChatConversation conversation = conversation(10L, ChatService.TYPE_SINGLE, "1:2", null);
        when(conversationMapper.selectById(10L)).thenReturn(conversation);
        when(memberMapper.selectOne(any())).thenReturn(member(10L, 1L, ChatService.ROLE_MEMBER));
        ChatMessage existing = message(400L, 10L, 1L, "old", "cid-1");
        when(messageMapper.selectOne(any())).thenReturn(existing);

        ChatMessageDTO dto = service.send(10L, 1L, "again", "cid-1");

        assertThat(dto.id()).isEqualTo(400L);
        verify(messageMapper, never()).insert(any(ChatMessage.class));
    }

    @Test
    void sendRequeriesAfterUniqueKeyConflict() {
        ChatConversation conversation = conversation(10L, ChatService.TYPE_SINGLE, "1:2", null);
        when(conversationMapper.selectById(10L)).thenReturn(conversation);
        when(memberMapper.selectOne(any())).thenReturn(member(10L, 1L, ChatService.ROLE_MEMBER));
        ChatMessage existing = message(401L, 10L, 1L, "race", "cid-2");
        when(messageMapper.selectOne(any())).thenReturn(null, existing);
        doThrow(new DuplicateKeyException("uk")).when(messageMapper).insert(any(ChatMessage.class));

        ChatMessageDTO dto = service.send(10L, 1L, "race", "cid-2");

        assertThat(dto.id()).isEqualTo(401L);
    }

    @Test
    void listMessagesReversesDescPageAndClampsLimit() {
        ChatConversation conversation = conversation(10L, ChatService.TYPE_GROUP, null, "群");
        when(conversationMapper.selectById(10L)).thenReturn(conversation);
        when(memberMapper.selectOne(any())).thenReturn(member(10L, 1L, ChatService.ROLE_MEMBER));
        when(messageMapper.selectPageBefore(anyLong(), any(), anyInt())).thenReturn(List.of(
                message(3L, 10L, 2L, "c", null),
                message(2L, 10L, 1L, "b", null),
                message(1L, 10L, 2L, "a", null)));

        List<ChatMessageDTO> page = service.listMessages(10L, 1L, null, 2);

        assertThat(page).extracting(ChatMessageDTO::id).containsExactly(1L, 2L, 3L);
        verify(messageMapper).selectPageBefore(eq(10L), isNull(), eq(2));

        service.listMessages(10L, 1L, 9L, 999);
        verify(messageMapper).selectPageBefore(eq(10L), eq(9L), eq(100));
        service.listMessages(10L, 1L, null, 0);
        verify(messageMapper).selectPageBefore(eq(10L), isNull(), eq(50));
    }

    @Test
    void listMessagesRejectsMissingConversationAndNonMember() {
        when(conversationMapper.selectById(404L)).thenReturn(null);
        assertThatThrownBy(() -> service.listMessages(404L, 1L, null, 50))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.CHAT_CONVERSATION_NOT_FOUND.getCode());

        ChatConversation conversation = conversation(10L, ChatService.TYPE_GROUP, null, "群");
        when(conversationMapper.selectById(10L)).thenReturn(conversation);
        when(memberMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> service.listMessages(10L, 9L, null, 50))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.CHAT_NOT_MEMBER.getCode());
    }

    @Test
    void markReadUpdatesMemberAndRejectsNonMember() {
        ChatConversation conversation = conversation(10L, ChatService.TYPE_GROUP, null, "群");
        when(conversationMapper.selectById(10L)).thenReturn(conversation);
        when(memberMapper.selectOne(any())).thenReturn(member(10L, 1L, ChatService.ROLE_MEMBER));

        service.markRead(10L, 1L);
        verify(memberMapper).update(any(), any());

        when(memberMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> service.markRead(10L, 9L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.CHAT_NOT_MEMBER.getCode());
    }

    @Test
    void listConversationsBuildsDisplayNameUnreadAndFallback() {
        ChatConversation single = conversation(10L, ChatService.TYPE_SINGLE, "1:2", null);
        ChatConversation group = conversation(20L, ChatService.TYPE_GROUP, null, "研发群");
        ChatConversation lonely = conversation(30L, ChatService.TYPE_SINGLE, "1:9", null);
        when(conversationMapper.selectConversationsByUser(1L)).thenReturn(List.of(single, group, lonely));
        when(memberMapper.selectList(any())).thenReturn(List.of(
                member(10L, 1L, ChatService.ROLE_MEMBER), member(10L, 2L, ChatService.ROLE_MEMBER),
                member(20L, 1L, ChatService.ROLE_OWNER),
                member(30L, 1L, ChatService.ROLE_MEMBER), member(30L, 9L, ChatService.ROLE_MEMBER)));
        when(messageMapper.countUnread(10L, 1L)).thenReturn(3L);
        when(messageMapper.countUnread(20L, 1L)).thenReturn(0L);
        when(messageMapper.countUnread(30L, 1L)).thenReturn(0L);
        when(userApi.batchGet(anyCollection())).thenReturn(List.of(
                new UserBriefDTO(2L, "u2", "小明", "王二", null)));

        List<ConversationDTO> conversations = service.listConversations(1L);

        assertThat(conversations).hasSize(3);
        ConversationDTO singleDto = conversations.get(0);
        assertThat(singleDto.displayName()).isEqualTo("小明");
        assertThat(singleDto.unreadCount()).isEqualTo(3);
        assertThat(singleDto.lastMessage()).isNull();
        ConversationDTO groupDto = conversations.get(1);
        assertThat(groupDto.displayName()).isEqualTo("研发群");
        assertThat(groupDto.unreadCount()).isZero();
        ConversationDTO lonelyDto = conversations.get(2);
        assertThat(lonelyDto.displayName()).isEqualTo("用户9");
    }

    @Test
    void currentUserMissingRejected() {
        when(tenantCtxProvider.current()).thenReturn(Optional.empty());
        assertThatThrownBy(service::currentUserId)
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.CHAT_NOT_MEMBER.getCode());
    }

    @Test
    void unreadSqlHandlesNullLastReadAt() throws NoSuchMethodException {
        Select select = ChatMessageMapper.class
                .getMethod("countUnread", long.class, long.class)
                .getAnnotation(Select.class);
        assertThat(select).isNotNull();
        String sql = String.join(" ", select.value());
        assertThat(sql).contains("COALESCE(cm.last_read_at, '-infinity')");
        assertThat(sql).contains("sender_id <> #{userId}");
    }

    @Test
    void currentUserFromContextUsedForRestOperations() {
        when(tenantCtxProvider.current()).thenReturn(Optional.of(
                new TenantContext(1L, "admin", 1L, "/", true, "s", 0)));
        assertThat(service.currentUserId()).isEqualTo(1L);
    }

    private static ChatConversation conversation(Long id, String type, String singleKey, String name) {
        ChatConversation conversation = new ChatConversation();
        conversation.setId(id);
        conversation.setType(type);
        conversation.setSingleKey(singleKey);
        conversation.setName(name);
        conversation.setOwnerId(1L);
        conversation.setOrgId(0L);
        return conversation;
    }

    private static ChatMember member(Long conversationId, Long userId, String role) {
        ChatMember member = new ChatMember();
        member.setId(conversationId * 10 + userId);
        member.setConversationId(conversationId);
        member.setUserId(userId);
        member.setRole(role);
        return member;
    }

    private static ChatMessage message(Long id, Long conversationId, Long senderId, String content,
            String clientMsgId) {
        ChatMessage message = new ChatMessage();
        message.setId(id);
        message.setConversationId(conversationId);
        message.setSenderId(senderId);
        message.setContent(content);
        message.setContentType(ChatService.CONTENT_TEXT);
        message.setClientMsgId(clientMsgId);
        message.setCreatedAt(Instant.now());
        return message;
    }
}
