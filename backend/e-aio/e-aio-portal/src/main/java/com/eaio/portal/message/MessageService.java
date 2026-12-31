package com.eaio.portal.message;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.util.StringUtils;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.portal.api.PortalErrorCode;
import com.eaio.portal.api.dto.MessageDTO;
import com.eaio.portal.api.dto.MessageQuery;
import com.eaio.portal.api.dto.MessageReceiptDTO;
import com.eaio.portal.api.dto.NotifySendCmd;
import com.eaio.portal.api.dto.UnreadCountDTO;
import com.eaio.portal.infrastructure.persistence.entity.MessageEntity;
import com.eaio.portal.infrastructure.persistence.entity.MessageRecipientEntity;
import com.eaio.portal.infrastructure.persistence.mapper.MessageMapper;
import com.eaio.portal.infrastructure.persistence.mapper.MessageRecipientMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class MessageService {

    private static final Set<String> CATEGORIES = Set.of("SYSTEM", "APPROVAL", "TODO", "NOTICE", "OA", "SECURITY");
    private static final Set<String> PRIORITIES = Set.of("LOW", "NORMAL", "HIGH", "URGENT");
    private static final int CONTENT_SUMMARY_LENGTH = 200;
    private static final int MAX_RECEIVERS = 500;

    private final MessageMapper messageMapper;
    private final MessageRecipientMapper recipientMapper;
    private final UserApi userApi;
    private final AuditApi auditApi;
    private final IdGenerator idGenerator;

    @Value("${eaio.portal.message.page-size-max:100}")
    private int pageSizeMax = 100;

    public MessageService(MessageMapper messageMapper, MessageRecipientMapper recipientMapper,
            UserApi userApi, AuditApi auditApi, IdGenerator idGenerator) {
        this.messageMapper = messageMapper;
        this.recipientMapper = recipientMapper;
        this.userApi = userApi;
        this.auditApi = auditApi;
        this.idGenerator = idGenerator;
    }

    public long send(NotifySendCmd cmd) {
        return send(0L, "系统", cmd, null);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public long send(long senderId, String senderName, NotifySendCmd cmd, Instant expireAt) {
        if (cmd == null) {
            throw new BusinessException(PortalErrorCode.NOTIFY_CONTENT_INVALID);
        }
        String category = normalizeCategory(cmd.category());
        String priority = normalizePriority(cmd.priority());
        String title = cmd.title();
        String content = cmd.content();
        if (StringUtils.isBlank(title) || title.length() > 256
                || StringUtils.isBlank(content) || content.length() > 4096) {
            throw new BusinessException(PortalErrorCode.NOTIFY_CONTENT_INVALID);
        }
        List<Long> userIds = validateReceivers(cmd.userIds());
        Set<Long> mentioned = validateMentioned(cmd.mentionedUserIds(), userIds);
        if (StringUtils.isNotBlank(cmd.link()) && cmd.link().length() > 512) {
            throw new BusinessException(PortalErrorCode.NOTIFY_CONTENT_INVALID);
        }

        String idempotencyKey = StringUtils.isBlank(cmd.idempotencyKey()) ? null : cmd.idempotencyKey().trim();
        if (idempotencyKey != null) {
            MessageEntity existing = messageMapper.selectOne(new LambdaQueryWrapper<MessageEntity>()
                    .eq(MessageEntity::getIdempotencyKey, idempotencyKey)
                    .eq(MessageEntity::getDeleted, false)
                    .last("LIMIT 1"));
            if (existing != null) {
                return existing.getId();
            }
        }

        Instant now = Instant.now();
        MessageEntity message = new MessageEntity();
        message.setId(idGenerator.nextId());
        message.setCategory(category);
        message.setTitle(title.trim());
        message.setContent(content);
        message.setSenderId(senderId);
        message.setSenderName(StringUtils.isBlank(senderName) ? "系统" : StringUtils.truncate(senderName, 128));
        message.setBizType(cmd.bizType());
        message.setBizId(cmd.bizId());
        message.setLink(StringUtils.isBlank(cmd.link()) ? null : cmd.link().trim());
        message.setPriority(priority);
        message.setSourceEventId(cmd.sourceEventId());
        message.setIdempotencyKey(idempotencyKey);
        message.setPublishedAt(now);
        message.setExpireAt(expireAt);
        message.setDeleted(false);
        message.setCreatedAt(now);
        message.setUpdatedAt(now);
        try {
            messageMapper.insert(message);
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            if (idempotencyKey != null) {
                MessageEntity existing = messageMapper.selectOne(new LambdaQueryWrapper<MessageEntity>()
                        .eq(MessageEntity::getIdempotencyKey, idempotencyKey)
                        .eq(MessageEntity::getDeleted, false)
                        .last("LIMIT 1"));
                if (existing != null) {
                    return existing.getId();
                }
            }
            throw ex;
        }

        for (Long userId : userIds) {
            MessageRecipientEntity recipient = new MessageRecipientEntity();
            recipient.setId(idGenerator.nextId());
            recipient.setMessageId(message.getId());
            recipient.setUserId(userId);
            recipient.setRead(false);
            recipient.setMentioned(mentioned.contains(userId));
            recipient.setDeleted(false);
            recipient.setCreatedAt(now);
            recipientMapper.insert(recipient);
        }

        if ("SYSTEM".equals(category) || "SECURITY".equals(category)) {
            recordSendAudit(senderId, senderName, message.getId(), category, userIds.size(), idempotencyKey);
        }
        return message.getId();
    }

    public PageResult<MessageDTO> getPage(long userId, MessageQuery query) {
        if (query == null) {
            query = new MessageQuery(null, null, null, 1, 20);
        }
        String category = categoryOrNull(query.category());
        Boolean read = readOrNull(query.read());
        String keyword = likeKeyword(query.keyword());
        int pageNum = Math.max(1, query.pageNum());
        int pageSize = Math.min(Math.max(1, query.pageSize()), pageSizeMax);
        long offset = (long) (pageNum - 1) * pageSize;
        Instant now = Instant.now();

        long total = recipientMapper.countVisiblePage(userId, category, read, keyword, now);
        List<MessagePageRow> rows = recipientMapper.selectVisiblePage(userId, category, read, keyword,
                now, pageSize, offset);
        List<MessageDTO> records = new ArrayList<>(rows.size());
        for (MessagePageRow row : rows) {
            records.add(toDto(row, true));
        }
        return PageResult.from(pageNum, pageSize, total, records);
    }

    public MessageDTO get(long userId, long messageId) {
        return toDto(requireVisible(userId, messageId), false);
    }

    public void read(long userId, long messageId) {
        requireVisible(userId, messageId);
        recipientMapper.markRead(userId, messageId, Instant.now());
    }

    public void readAll(long userId, String category) {
        recipientMapper.markAllRead(userId, categoryOrNull(category), Instant.now());
    }

    public UnreadCountResult getUnreadCount(long userId) {
        List<UnreadCountDTO> categories = recipientMapper.selectUnreadCounts(userId, Instant.now());
        long total = categories.stream().mapToLong(UnreadCountDTO::count).sum();
        return new UnreadCountResult(total, categories);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(long userId, long messageId) {
        requireVisible(userId, messageId);
        recipientMapper.softDelete(userId, messageId);
        auditApi.record(new AuditEventCmd(UUID.randomUUID(), "portal_message:" + messageId + ":" + userId,
                Instant.now(), userId, null, null, "portal", AuditAction.DELETE,
                "PORTAL_MESSAGE_RECIPIENT", messageId + ":" + userId,
                "删除门户消息", null, Map.of("messageId", messageId, "userId", userId),
                AuditResult.SUCCESS, null, null, null, null, null, null, null, AuditSource.SYNC));
    }

    public PageResult<MessageReceiptDTO> getReceipts(long userId, long messageId, int pageNum, int pageSize) {
        MessageEntity message = messageMapper.selectById(messageId);
        if (message == null || Boolean.TRUE.equals(message.getDeleted())) {
            throw new BusinessException(PortalErrorCode.MESSAGE_NOT_FOUND);
        }
        boolean canViewAll = hasReceiptAuthority();
        if (!canViewAll && (message.getSenderId() == null || message.getSenderId() != userId)) {
            throw new BusinessException(PortalErrorCode.MESSAGE_ACCESS_DENIED);
        }
        int safePageNum = Math.max(1, pageNum);
        int safePageSize = Math.min(Math.max(1, pageSize), pageSizeMax);
        long offset = (long) (safePageNum - 1) * safePageSize;
        long total = recipientMapper.countReceipts(messageId);
        List<MessageRecipientEntity> recipients = recipientMapper.selectReceiptPage(messageId,
                safePageSize, offset);
        List<Long> userIds = recipients.stream().map(MessageRecipientEntity::getUserId).toList();
        Map<Long, String> names = new java.util.HashMap<>();
        if (!userIds.isEmpty()) {
            for (UserBriefDTO user : userApi.batchGet(userIds)) {
                names.put(user.id(), StringUtils.isNotBlank(user.nickname()) ? user.nickname() : user.username());
            }
        }
        List<MessageReceiptDTO> records = new ArrayList<>(recipients.size());
        for (MessageRecipientEntity recipient : recipients) {
            records.add(new MessageReceiptDTO(recipient.getUserId(),
                    names.getOrDefault(recipient.getUserId(), String.valueOf(recipient.getUserId())),
                    Boolean.TRUE.equals(recipient.getRead()), recipient.getReadAt(),
                    Boolean.TRUE.equals(recipient.getMentioned())));
        }
        return PageResult.from(safePageNum, safePageSize, total, records);
    }

    private MessagePageRow requireVisible(long userId, long messageId) {
        MessagePageRow row = recipientMapper.selectVisibleOne(userId, messageId);
        if (row != null) {
            MessageEntity message = messageMapper.selectById(messageId);
            if (message != null && message.getExpireAt() != null && !message.getExpireAt().isAfter(Instant.now())) {
                throw new BusinessException(PortalErrorCode.MESSAGE_EXPIRED);
            }
            return row;
        }
        MessageEntity message = messageMapper.selectById(messageId);
        if (message != null && !Boolean.TRUE.equals(message.getDeleted())) {
            throw new BusinessException(PortalErrorCode.MESSAGE_ACCESS_DENIED);
        }
        throw new BusinessException(PortalErrorCode.MESSAGE_NOT_FOUND);
    }

    private MessageDTO toDto(MessagePageRow row, boolean summary) {
        return new MessageDTO(row.getId(), row.getCategory(), row.getTitle(),
                summary ? StringUtils.truncate(row.getContent(), CONTENT_SUMMARY_LENGTH) : row.getContent(),
                row.getLink(), row.getPriority(), row.getSenderId(), row.getSenderName(),
                row.getBizType(), row.getBizId(), row.getPublishedAt(),
                Boolean.TRUE.equals(row.getRead()), row.getReadAt(), Boolean.TRUE.equals(row.getMentioned()));
    }

    private String normalizeCategory(String category) {
        if (StringUtils.isBlank(category)) {
            return "SYSTEM";
        }
        String value = category.trim().toUpperCase(java.util.Locale.ROOT);
        if (!CATEGORIES.contains(value)) {
            throw new BusinessException(PortalErrorCode.MESSAGE_CATEGORY_INVALID);
        }
        return value;
    }

    private String categoryOrNull(String category) {
        if (StringUtils.isBlank(category)) {
            return null;
        }
        String value = category.trim().toUpperCase(java.util.Locale.ROOT);
        if (!CATEGORIES.contains(value)) {
            throw new BusinessException(PortalErrorCode.MESSAGE_CATEGORY_INVALID);
        }
        return value;
    }

    private Boolean readOrNull(String read) {
        if (StringUtils.isBlank(read)) {
            return null;
        }
        String value = read.trim().toUpperCase(java.util.Locale.ROOT);
        if ("READ".equals(value)) {
            return Boolean.TRUE;
        }
        if ("UNREAD".equals(value)) {
            return Boolean.FALSE;
        }
        throw new BusinessException(PortalErrorCode.MESSAGE_CATEGORY_INVALID);
    }

    private String likeKeyword(String keyword) {
        if (StringUtils.isBlank(keyword)) {
            return null;
        }
        String trimmed = keyword.trim();
        if (trimmed.length() > 128) {
            throw new BusinessException(PortalErrorCode.NOTIFY_CONTENT_INVALID);
        }
        String escaped = trimmed.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    private String normalizePriority(String priority) {
        if (StringUtils.isBlank(priority)) {
            return "NORMAL";
        }
        String value = priority.trim().toUpperCase(java.util.Locale.ROOT);
        if (!PRIORITIES.contains(value)) {
            throw new BusinessException(PortalErrorCode.NOTIFY_CONTENT_INVALID);
        }
        return value;
    }

    private List<Long> validateReceivers(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty() || userIds.size() > MAX_RECEIVERS) {
            throw new BusinessException(PortalErrorCode.NOTIFY_RECEIVER_INVALID);
        }
        Set<Long> unique = new LinkedHashSet<>();
        for (Long userId : userIds) {
            if (userId == null || userId <= 0) {
                throw new BusinessException(PortalErrorCode.NOTIFY_RECEIVER_INVALID);
            }
            unique.add(userId);
        }
        List<Long> ids = new ArrayList<>(unique);
        if (userApi.batchGet(ids).size() != ids.size()) {
            throw new BusinessException(PortalErrorCode.NOTIFY_RECEIVER_INVALID);
        }
        return ids;
    }

    private Set<Long> validateMentioned(Collection<Long> mentionedUserIds, List<Long> userIds) {
        Set<Long> allowed = new LinkedHashSet<>(userIds);
        Set<Long> mentioned = new LinkedHashSet<>();
        if (mentionedUserIds != null) {
            for (Long userId : mentionedUserIds) {
                if (userId == null || !allowed.contains(userId)) {
                    throw new BusinessException(PortalErrorCode.NOTIFY_RECEIVER_INVALID);
                }
                mentioned.add(userId);
            }
        }
        return mentioned;
    }

    private boolean hasReceiptAuthority() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "portal:message:receipt".equals(authority.getAuthority()));
    }

    private void recordSendAudit(long senderId, String senderName, long messageId, String category,
            int receiverCount, String idempotencyKey) {
        java.util.Map<String, Object> details = new java.util.HashMap<>();
        details.put("messageId", messageId);
        details.put("category", category);
        details.put("receiverCount", receiverCount);
        if (idempotencyKey != null) {
            details.put("idempotencyKey", idempotencyKey);
        }
        auditApi.record(new AuditEventCmd(UUID.randomUUID(), "portal_message:" + messageId,
                Instant.now(), senderId > 0 ? senderId : null,
                senderId > 0 ? senderName : null, null, "portal", AuditAction.CREATE,
                "PORTAL_MESSAGE", String.valueOf(messageId),
                "发送" + ("SECURITY".equals(category) ? "安全" : "系统") + "消息",
                null, details, AuditResult.SUCCESS, null, null, null,
                null, null, null, null, AuditSource.SYNC));
    }
}
