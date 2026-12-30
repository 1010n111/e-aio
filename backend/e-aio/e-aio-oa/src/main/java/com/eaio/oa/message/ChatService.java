package com.eaio.oa.message;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.eaio.audit.api.AuditAction;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.oa.api.MessageApi;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.ChatMessageDTO;
import com.eaio.oa.api.dto.ConversationDTO;
import com.eaio.oa.support.OaAuditSupport;
import com.eaio.oa.support.OaProperties;
import com.eaio.oa.support.OaRedisLock;
import com.eaio.oa.support.OaRedisLock.LockHandle;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class ChatService implements MessageApi {

    public static final String TYPE_SINGLE = "SINGLE";
    public static final String TYPE_GROUP = "GROUP";
    public static final String ROLE_OWNER = "OWNER";
    public static final String ROLE_MEMBER = "MEMBER";
    public static final String CONTENT_TEXT = "TEXT";

    private static final int GROUP_MAX_MEMBERS = 200;
    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 100;
    private static final int GROUP_NAME_MAX_LENGTH = 128;
    private static final Duration LOCK_TTL = Duration.ofSeconds(5);
    private static final Duration LOCK_WAIT = Duration.ofSeconds(2);

    private final ChatConversationMapper conversationMapper;
    private final ChatMemberMapper memberMapper;
    private final ChatMessageMapper messageMapper;
    private final UserApi userApi;
    private final IdGenerator idGenerator;
    private final OaRedisLock redisLock;
    private final OaAuditSupport auditSupport;
    private final OaProperties properties;
    private final TenantCtxProvider tenantCtxProvider;

    public ChatService(ChatConversationMapper conversationMapper, ChatMemberMapper memberMapper,
            ChatMessageMapper messageMapper, UserApi userApi, IdGenerator idGenerator, OaRedisLock redisLock,
            OaAuditSupport auditSupport, OaProperties properties, TenantCtxProvider tenantCtxProvider) {
        this.conversationMapper = conversationMapper;
        this.memberMapper = memberMapper;
        this.messageMapper = messageMapper;
        this.userApi = userApi;
        this.idGenerator = idGenerator;
        this.redisLock = redisLock;
        this.auditSupport = auditSupport;
        this.properties = properties;
        this.tenantCtxProvider = tenantCtxProvider;
    }

    public long currentUserId() {
        return tenantCtxProvider.current().map(TenantContext::userId)
                .orElseThrow(() -> new BusinessException(OaErrorCode.CHAT_NOT_MEMBER));
    }

    private Long currentOrgId() {
        return tenantCtxProvider.current().map(TenantContext::orgId).orElse(0L);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConversationDTO> listConversations(long userId) {
        List<ChatConversation> conversations = conversationMapper.selectConversationsByUser(userId);
        if (conversations.isEmpty()) {
            return List.of();
        }
        List<Long> conversationIds = conversations.stream().map(ChatConversation::getId).toList();
        List<ChatMember> members = memberMapper.selectList(new QueryWrapper<ChatMember>()
                .in("conversation_id", conversationIds));
        Map<Long, List<ChatMember>> membersByConversation = members.stream()
                .collect(Collectors.groupingBy(ChatMember::getConversationId));

        Map<Long, ChatMessage> lastMessageByConversation = new LinkedHashMap<>();
        Set<Long> userIds = new HashSet<>();
        for (ChatConversation conversation : conversations) {
            List<ChatMember> conversationMembers =
                    membersByConversation.getOrDefault(conversation.getId(), List.of());
            if (TYPE_SINGLE.equals(conversation.getType())) {
                conversationMembers.stream()
                        .filter(member -> member.getUserId() != null && member.getUserId() != userId)
                        .findFirst()
                        .ifPresent(member -> userIds.add(member.getUserId()));
            }
            ChatMessage lastMessage = messageMapper.selectOne(new QueryWrapper<ChatMessage>()
                    .eq("conversation_id", conversation.getId())
                    .orderByDesc("created_at")
                    .orderByDesc("id")
                    .last("LIMIT 1"));
            if (lastMessage != null) {
                lastMessageByConversation.put(conversation.getId(), lastMessage);
                userIds.add(lastMessage.getSenderId());
            }
        }
        Map<Long, UserBriefDTO> users = loadUsers(userIds);

        List<ConversationDTO> result = new ArrayList<>();
        for (ChatConversation conversation : conversations) {
            List<ChatMember> conversationMembers =
                    membersByConversation.getOrDefault(conversation.getId(), List.of());
            Long otherUserId = TYPE_SINGLE.equals(conversation.getType())
                    ? conversationMembers.stream()
                            .filter(member -> member.getUserId() != null && member.getUserId() != userId)
                            .map(ChatMember::getUserId)
                            .findFirst()
                            .orElse(null)
                    : null;
            ChatMessage lastMessage = lastMessageByConversation.get(conversation.getId());
            long unreadCount = messageMapper.countUnread(conversation.getId(), userId);
            result.add(new ConversationDTO(conversation.getId(), conversation.getType(), conversation.getName(),
                    conversation.getOwnerId(), resolveDisplayName(conversation, otherUserId, users),
                    lastMessage == null ? null : lastMessage.getContent(), conversation.getLastMessageAt(),
                    (int) unreadCount));
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChatMessageDTO> listMessages(long conversationId, long userId, Long beforeId, int limit) {
        requireConversation(conversationId);
        requireMember(conversationId, userId);
        int normalizedLimit = normalizeLimit(limit);
        List<ChatMessage> messages = new ArrayList<>(
                messageMapper.selectPageBefore(conversationId, beforeId, normalizedLimit));
        Collections.reverse(messages);
        return toMessageDTOs(messages);
    }

    @Transactional
    public ChatMessageDTO send(long conversationId, long senderId, String content, String clientMsgId) {
        requireConversation(conversationId);
        requireMember(conversationId, senderId);
        if (content == null || content.isBlank()
                || content.length() > properties.getChat().getMaxMessageLength()) {
            throw new BusinessException(OaErrorCode.CHAT_MESSAGE_TOO_LONG);
        }
        String normalizedClientMsgId = blankToNull(clientMsgId);
        if (normalizedClientMsgId != null) {
            ChatMessage existing = findByClientMsgId(senderId, normalizedClientMsgId);
            if (existing != null) {
                return toMessageDTOs(List.of(existing)).get(0);
            }
        }

        Instant now = Instant.now();
        ChatMessage message = new ChatMessage();
        message.setId(idGenerator.nextId());
        message.setConversationId(conversationId);
        message.setSenderId(senderId);
        message.setContent(content);
        message.setContentType(CONTENT_TEXT);
        message.setClientMsgId(normalizedClientMsgId);
        message.setCreatedAt(now);
        message.setDeleted(false);
        try {
            messageMapper.insert(message);
        } catch (DuplicateKeyException ex) {
            if (normalizedClientMsgId != null) {
                ChatMessage existing = findByClientMsgId(senderId, normalizedClientMsgId);
                if (existing != null) {
                    return toMessageDTOs(List.of(existing)).get(0);
                }
            }
            throw ex;
        }

        conversationMapper.update(null, new UpdateWrapper<ChatConversation>()
                .eq("id", conversationId)
                .set("last_message_at", now)
                .set("updated_at", now)
                .set("updated_by", senderId));
        memberMapper.update(null, new UpdateWrapper<ChatMember>()
                .eq("conversation_id", conversationId)
                .eq("user_id", senderId)
                .set("last_read_at", now)
                .set("updated_at", now)
                .set("updated_by", senderId));
        return toMessageDTOs(List.of(message)).get(0);
    }

    @Override
    @Transactional
    public long sendMessage(long conversationId, long senderId, String content) {
        return send(conversationId, senderId, content, null).id();
    }

    @Transactional
    public void markRead(long conversationId, long userId) {
        requireConversation(conversationId);
        requireMember(conversationId, userId);
        Instant now = Instant.now();
        memberMapper.update(null, new UpdateWrapper<ChatMember>()
                .eq("conversation_id", conversationId)
                .eq("user_id", userId)
                .set("last_read_at", now)
                .set("updated_at", now)
                .set("updated_by", userId));
    }

    @Transactional
    public ConversationDTO getOrCreateSingleForCurrent(Long targetUserId) {
        long userId = currentUserId();
        if (targetUserId == null) {
            throw new BusinessException(OaErrorCode.CHAT_MEMBER_INVALID);
        }
        long conversationId = getOrCreateSingleConversation(userId, targetUserId);
        return listConversations(userId).stream()
                .filter(conversation -> conversation.id().equals(conversationId))
                .findFirst()
                .orElseThrow(() -> new BusinessException(OaErrorCode.CHAT_CONVERSATION_NOT_FOUND));
    }

    @Override
    @Transactional
    public long getOrCreateSingleConversation(long userA, long userB) {
        return createSingleConversation(userA, userB, 0L).getId();
    }

    private ChatConversation createSingleConversation(long userA, long userB, Long orgId) {
        if (userA == userB) {
            throw new BusinessException(OaErrorCode.CHAT_SINGLE_SELF_FORBIDDEN);
        }
        List<UserBriefDTO> users = userApi.batchGet(List.of(userA, userB));
        if (users.size() != 2) {
            throw new BusinessException(OaErrorCode.CHAT_MEMBER_INVALID);
        }
        long minUser = Math.min(userA, userB);
        long maxUser = Math.max(userA, userB);
        String singleKey = minUser + ":" + maxUser;

        Optional<LockHandle> lock = redisLock.tryLock(LOCK_TTL, LOCK_WAIT,
                "oa", "chat", "single", singleKey);
        LockHandle lockHandle = lock.orElse(null);
        boolean transactionSynchronization = TransactionSynchronizationManager.isSynchronizationActive();
        if (lockHandle != null && transactionSynchronization) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    lockHandle.close();
                }
            });
        }
        try {
            ChatConversation existing = findBySingleKey(singleKey);
            if (existing != null) {
                return existing;
            }
            Instant now = Instant.now();
            ChatConversation conversation = new ChatConversation();
            conversation.setId(idGenerator.nextId());
            conversation.setType(TYPE_SINGLE);
            conversation.setSingleKey(singleKey);
            conversation.setName(null);
            conversation.setOwnerId(userA);
            conversation.setOrgId(orgId == null ? 0L : orgId);
            conversation.setLastMessageAt(null);
            conversation.setCreatedAt(now);
            conversation.setCreatedBy(userA);
            conversation.setUpdatedAt(now);
            conversation.setUpdatedBy(userA);
            conversation.setVersion(0);
            conversation.setDeleted(false);
            try {
                conversationMapper.insert(conversation);
            } catch (DuplicateKeyException ex) {
                ChatConversation raced = findBySingleKey(singleKey);
                if (raced != null) {
                    return raced;
                }
                throw ex;
            }
            insertMember(conversation.getId(), userA, ROLE_MEMBER, now, userA);
            insertMember(conversation.getId(), userB, ROLE_MEMBER, now, userA);
            return conversation;
        } finally {
            if (lockHandle != null && !transactionSynchronization) {
                lockHandle.close();
            }
        }
    }

    @Transactional
    public ConversationDTO createGroupForCurrent(String name, List<Long> memberIds) {
        long ownerId = currentUserId();
        Long orgId = currentOrgId();
        long conversationId = createGroup(ownerId, name, memberIds, orgId).getId();
        return listConversations(ownerId).stream()
                .filter(conversation -> conversation.id().equals(conversationId))
                .findFirst()
                .orElseThrow(() -> new BusinessException(OaErrorCode.CHAT_CONVERSATION_NOT_FOUND));
    }

    @Override
    @Transactional
    public long createGroup(long ownerId, String name, List<Long> memberIds) {
        return createGroup(ownerId, name, memberIds, 0L).getId();
    }

    private ChatConversation createGroup(long ownerId, String name, List<Long> memberIds, Long orgId) {
        String normalizedName = name == null ? null : name.trim();
        if (normalizedName == null || normalizedName.isEmpty()
                || normalizedName.length() > GROUP_NAME_MAX_LENGTH) {
            throw new BusinessException(OaErrorCode.CHAT_GROUP_NAME_REQUIRED);
        }
        Set<Long> memberIdSet = new LinkedHashSet<>();
        memberIdSet.add(ownerId);
        if (memberIds != null) {
            memberIds.stream().filter(id -> id != null).forEach(memberIdSet::add);
        }
        if (memberIdSet.size() > GROUP_MAX_MEMBERS) {
            throw new BusinessException(OaErrorCode.CHAT_MEMBER_INVALID);
        }
        List<UserBriefDTO> users = userApi.batchGet(memberIdSet);
        if (users.size() != memberIdSet.size()) {
            throw new BusinessException(OaErrorCode.CHAT_MEMBER_INVALID);
        }

        Instant now = Instant.now();
        ChatConversation conversation = new ChatConversation();
        conversation.setId(idGenerator.nextId());
        conversation.setType(TYPE_GROUP);
        conversation.setSingleKey(null);
        conversation.setName(normalizedName);
        conversation.setOwnerId(ownerId);
        conversation.setOrgId(orgId == null ? 0L : orgId);
        conversation.setLastMessageAt(null);
        conversation.setCreatedAt(now);
        conversation.setCreatedBy(ownerId);
        conversation.setUpdatedAt(now);
        conversation.setUpdatedBy(ownerId);
        conversation.setVersion(0);
        conversation.setDeleted(false);
        conversationMapper.insert(conversation);

        insertMember(conversation.getId(), ownerId, ROLE_OWNER, now, ownerId);
        for (Long memberId : memberIdSet) {
            if (memberId == ownerId) {
                continue;
            }
            insertMember(conversation.getId(), memberId, ROLE_MEMBER, now, ownerId);
        }

        auditSupport.record(ownerId, conversation.getOrgId(), "CHAT_CONVERSATION", conversation.getId(),
                AuditAction.CREATE, "创建群聊：" + normalizedName,
                Map.of("type", TYPE_GROUP, "name", normalizedName, "memberCount", memberIdSet.size()));
        return conversation;
    }

    private void insertMember(long conversationId, long userId, String role, Instant now, long operatorId) {
        ChatMember member = new ChatMember();
        member.setId(idGenerator.nextId());
        member.setConversationId(conversationId);
        member.setUserId(userId);
        member.setRole(role);
        member.setLastReadAt(null);
        member.setJoinedAt(now);
        member.setCreatedAt(now);
        member.setCreatedBy(operatorId);
        member.setUpdatedAt(now);
        member.setUpdatedBy(operatorId);
        member.setVersion(0);
        member.setDeleted(false);
        memberMapper.insert(member);
    }

    private ChatConversation requireConversation(long conversationId) {
        ChatConversation conversation = conversationMapper.selectById(conversationId);
        if (conversation == null) {
            throw new BusinessException(OaErrorCode.CHAT_CONVERSATION_NOT_FOUND);
        }
        return conversation;
    }

    private ChatMember requireMember(long conversationId, long userId) {
        ChatMember member = memberMapper.selectOne(new QueryWrapper<ChatMember>()
                .eq("conversation_id", conversationId)
                .eq("user_id", userId));
        if (member == null) {
            throw new BusinessException(OaErrorCode.CHAT_NOT_MEMBER);
        }
        return member;
    }

    private ChatConversation findBySingleKey(String singleKey) {
        return conversationMapper.selectOne(new QueryWrapper<ChatConversation>()
                .eq("single_key", singleKey));
    }

    private ChatMessage findByClientMsgId(long senderId, String clientMsgId) {
        return messageMapper.selectOne(new QueryWrapper<ChatMessage>()
                .eq("sender_id", senderId)
                .eq("client_msg_id", clientMsgId));
    }

    private List<ChatMessageDTO> toMessageDTOs(List<ChatMessage> messages) {
        if (messages.isEmpty()) {
            return List.of();
        }
        Set<Long> senderIds = messages.stream().map(ChatMessage::getSenderId).collect(Collectors.toSet());
        Map<Long, UserBriefDTO> users = loadUsers(senderIds);
        return messages.stream()
                .map(message -> new ChatMessageDTO(message.getId(), message.getConversationId(),
                        message.getSenderId(), resolveUserName(message.getSenderId(), users),
                        message.getContent(), message.getContentType(), message.getCreatedAt()))
                .toList();
    }

    private Map<Long, UserBriefDTO> loadUsers(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return userApi.batchGet(userIds).stream()
                .collect(Collectors.toMap(UserBriefDTO::id, user -> user, (first, second) -> first));
    }

    private String resolveUserName(Long userId, Map<Long, UserBriefDTO> users) {
        UserBriefDTO user = users.get(userId);
        if (user == null) {
            return "用户" + userId;
        }
        String name = firstNonBlank(user.nickname(), user.realName(), user.username());
        return name != null ? name : "用户" + userId;
    }

    private String resolveDisplayName(ChatConversation conversation, Long otherUserId,
            Map<Long, UserBriefDTO> users) {
        if (TYPE_GROUP.equals(conversation.getType())) {
            return conversation.getName();
        }
        if (otherUserId == null) {
            return "用户" + conversation.getId();
        }
        return resolveUserName(otherUserId, users);
    }

    private int normalizeLimit(Integer limit) {
        if (limit == null || limit <= 0) {
            return DEFAULT_LIMIT;
        }
        return Math.min(limit, MAX_LIMIT);
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
