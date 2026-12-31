package com.eaio.portal.notify;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.util.SensitiveUtils;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.UserDTO;
import com.eaio.platform.api.NotifyTemplateApi;
import com.eaio.portal.api.NotifyApi;
import com.eaio.portal.api.PortalErrorCode;
import com.eaio.portal.api.dto.NotifyBatchCmd;
import com.eaio.portal.api.dto.NotifySendCmd;
import com.eaio.portal.api.dto.NotifyTaskDTO;
import com.eaio.portal.api.dto.NotifyTaskQuery;
import com.eaio.portal.infrastructure.persistence.entity.NotifyTaskEntity;
import com.eaio.portal.infrastructure.persistence.mapper.NotifyTaskMapper;
import com.eaio.portal.message.MessageService;
import com.eaio.portal.support.PortalProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class NotifyServiceImpl implements NotifyApi {

    private static final List<String> CHANNELS = List.of("SITE", "EMAIL", "SMS", "WECOM", "DINGTALK");

    private final NotifyTaskMapper taskMapper;
    private final MessageService messageService;
    private final NotifyTemplateApi templateApi;
    private final UserApi userApi;
    private final AuditApi auditApi;
    private final IdGenerator idGenerator;
    private final PortalProperties properties;

    public NotifyServiceImpl(NotifyTaskMapper taskMapper,
                             MessageService messageService,
                             NotifyTemplateApi templateApi,
                             UserApi userApi,
                             AuditApi auditApi,
                             IdGenerator idGenerator,
                             PortalProperties properties) {
        this.taskMapper = taskMapper;
        this.messageService = messageService;
        this.templateApi = templateApi;
        this.userApi = userApi;
        this.auditApi = auditApi;
        this.idGenerator = idGenerator;
        this.properties = properties;
    }

    @Override
    public long send(NotifySendCmd cmd) {
        if (cmd == null) {
            throw new BusinessException(PortalErrorCode.NOTIFY_CONTENT_INVALID);
        }
        String channel = normalizeChannel(cmd.channel());
        NotifySendCmd resolved = resolveContent(cmd);
        if ("SITE".equals(channel)) {
            return messageService.send(resolved);
        }
        String key = requireIdempotencyKey(cmd.idempotencyKey());
        return createTasks(resolved, channel, key).getFirst();
    }

    @Override
    public List<Long> sendBatch(NotifyBatchCmd cmd) {
        if (cmd == null || cmd.cmd() == null || cmd.userIds() == null || cmd.userIds().isEmpty()) {
            throw new BusinessException(PortalErrorCode.NOTIFY_RECEIVER_INVALID);
        }
        int maxRecipients = Math.min(maxRecipients(), cmd.userIds().size());
        if (cmd.userIds().size() > maxRecipients) {
            throw new BusinessException(PortalErrorCode.NOTIFY_RECEIVER_INVALID);
        }
        String key = requireIdempotencyKey(cmd.cmd().idempotencyKey());
        List<Long> result = new ArrayList<>();
        for (Long userId : cmd.userIds()) {
            NotifySendCmd item = new NotifySendCmd(cmd.cmd().category(), cmd.cmd().channel(),
                    cmd.cmd().templateCode(), cmd.cmd().title(), cmd.cmd().content(), cmd.cmd().params(),
                    List.of(userId), cmd.cmd().mentionedUserIds(), cmd.cmd().receiverAddress(),
                    cmd.cmd().bizType(), cmd.cmd().bizId(), cmd.cmd().link(), cmd.cmd().priority(),
                    deriveKey(key, String.valueOf(userId)), cmd.cmd().sourceEventId());
            result.add(send(item));
        }
        return result;
    }

    @Override
    public long enqueue(NotifySendCmd cmd) {
        String channel = normalizeChannel(cmd == null ? null : cmd.channel());
        if ("SITE".equals(channel)) {
            throw new BusinessException(PortalErrorCode.NOTIFY_CHANNEL_UNSUPPORTED);
        }
        return send(cmd);
    }

    public PageResult<NotifyTaskDTO> getTaskPage(NotifyTaskQuery query) {
        int pageNum = Math.max(1, query == null ? 1 : query.pageNum());
        int pageSize = Math.min(100, Math.max(1, query == null ? 20 : query.pageSize()));
        String channel = normalizeOptionalChannel(query == null ? null : query.channel());
        String status = normalizeStatus(query == null ? null : query.status());
        long offset = (long) (pageNum - 1) * pageSize;
        List<NotifyTaskEntity> rows = taskMapper.selectPageRows(channel, status, pageSize, offset);
        long total = taskMapper.countPage(channel, status);
        List<NotifyTaskDTO> records = rows.stream().map(this::toDto).toList();
        return PageResult.from(pageNum, pageSize, total, records);
    }

    public void retry(long taskId) {
        NotifyTaskEntity task = taskMapper.selectById(taskId);
        if (task == null) {
            throw new BusinessException(PortalErrorCode.NOTIFY_TASK_NOT_FOUND);
        }
        if (!"FAILED".equals(task.getStatus())) {
            throw new BusinessException(PortalErrorCode.NOTIFY_TASK_STATUS_INVALID);
        }
        if (taskMapper.retryFailed(taskId, Instant.now()) != 1) {
            throw new BusinessException(PortalErrorCode.NOTIFY_TASK_STATUS_INVALID);
        }
    }

    private List<Long> createTasks(NotifySendCmd cmd, String channel, String key) {
        NotifyTaskEntity existing = taskMapper.selectOne(new LambdaQueryWrapper<NotifyTaskEntity>()
                .eq(NotifyTaskEntity::getIdempotencyKey, key).last("LIMIT 1"));
        if (existing != null) {
            return List.of(existing.getId());
        }
        String derivedPrefix = deriveKey(key, "");
        NotifyTaskEntity firstDerived = taskMapper.selectOne(new LambdaQueryWrapper<NotifyTaskEntity>()
                .eq(NotifyTaskEntity::getIdempotencyKey, derivedPrefix + "1").last("LIMIT 1"));
        if (firstDerived != null) {
            return taskMapper.selectList(new LambdaQueryWrapper<NotifyTaskEntity>()
                    .likeRight(NotifyTaskEntity::getIdempotencyKey, derivedPrefix)
                    .orderByAsc(NotifyTaskEntity::getId)).stream()
                    .map(NotifyTaskEntity::getId).toList();
        }
        List<NotifyTaskEntity> candidates = buildTasks(cmd, channel, key);
        Instant now = Instant.now();
        List<Long> ids = new ArrayList<>();
        for (NotifyTaskEntity entity : candidates) {
            try {
                taskMapper.insert(entity);
                ids.add(entity.getId());
                if ("SKIPPED".equals(entity.getStatus())) {
                    recordSkipAudit(entity);
                }
            } catch (DuplicateKeyException e) {
                NotifyTaskEntity duplicate = taskMapper.selectOne(new LambdaQueryWrapper<NotifyTaskEntity>()
                        .eq(NotifyTaskEntity::getIdempotencyKey, entity.getIdempotencyKey()).last("LIMIT 1"));
                if (duplicate == null) {
                    throw e;
                }
                ids.add(duplicate.getId());
            }
        }
        return ids;
    }

    private List<NotifyTaskEntity> buildTasks(NotifySendCmd cmd, String channel, String key) {
        List<Long> userIds = cmd.userIds();
        boolean explicitAddress = cmd.receiverAddress() != null && !cmd.receiverAddress().isBlank();
        List<Recipient> recipients = new ArrayList<>();
        if (explicitAddress) {
            recipients.add(new Recipient(userIds == null || userIds.isEmpty() ? null : userIds.getFirst(),
                    cmd.receiverAddress().trim()));
        } else {
            if (userIds == null || userIds.isEmpty() || userIds.size() > maxRecipients()) {
                throw new BusinessException(PortalErrorCode.NOTIFY_RECEIVER_INVALID);
            }
            if (userIds.stream().anyMatch(id -> id == null || id <= 0)) {
                throw new BusinessException(PortalErrorCode.NOTIFY_RECEIVER_INVALID);
            }
            for (Long userId : userIds) {
                recipients.add(new Recipient(userId, resolveAddress(channel, userId)));
            }
        }
        List<NotifyTaskEntity> tasks = new ArrayList<>();
        for (int i = 0; i < recipients.size(); i++) {
            Recipient recipient = recipients.get(i);
            String taskKey = recipients.size() == 1 ? key : deriveKey(key, String.valueOf(i + 1));
            NotifyTaskEntity entity = new NotifyTaskEntity();
            entity.setId(idGenerator.nextId());
            entity.setChannel(channel);
            entity.setTemplateCode(cmd.templateCode());
            entity.setTitle(cmd.title());
            entity.setContent(cmd.content());
            entity.setParamsJson(cmd.params() == null || cmd.params().isEmpty()
                    ? "{}" : JsonUtils.toJson(cmd.params()));
            entity.setBizType(cmd.bizType());
            entity.setBizId(cmd.bizId());
            entity.setReceiverUserId(recipient.userId());
            entity.setReceiverAddress(recipient.address());
            entity.setIdempotencyKey(taskKey);
            entity.setSourceEventId(cmd.sourceEventId());
            entity.setAttempts(0);
            entity.setMaxAttempts(Math.max(1, properties.getNotify().getMaxAttempts()));
            if (recipient.address() == null || recipient.address().isBlank()) {
                entity.setStatus("SKIPPED");
                entity.setLastError(missingAddressError(channel));
            } else {
                entity.setStatus("PENDING");
            }
            tasks.add(entity);
        }
        return tasks;
    }

    private String resolveAddress(String channel, long userId) {
        return switch (channel) {
            case "EMAIL" -> userApi.get(userId).map(UserDTO::email)
                    .filter(value -> value != null && !value.isBlank())
                    .map(String::trim).orElse(null);
            case "SMS" -> userApi.get(userId).map(UserDTO::mobile)
                    .filter(value -> value != null && !value.isBlank())
                    .map(String::trim).orElse(null);
            case "WECOM", "DINGTALK" -> properties.getNotify().urlFor(channel);
            default -> null;
        };
    }

    private static String missingAddressError(String channel) {
        return "WECOM".equals(channel) || "DINGTALK".equals(channel)
                ? "CHANNEL_NOT_CONFIGURED" : "NO_ADDRESS";
    }

    private NotifySendCmd resolveContent(NotifySendCmd cmd) {
        String title = cmd.title();
        String content = cmd.content();
        if (cmd.templateCode() != null && !cmd.templateCode().isBlank()) {
            try {
                NotifyTemplateApi.RenderedTemplate rendered = templateApi.render(
                        cmd.templateCode().trim(), cmd.params() == null ? Map.of() : cmd.params());
                if (rendered == null) {
                    throw new BusinessException(PortalErrorCode.NOTIFY_TEMPLATE_MISSING);
                }
                title = rendered.title();
                content = rendered.content();
            } catch (RuntimeException e) {
                if (e instanceof BusinessException business && business.getCode()
                        == PortalErrorCode.NOTIFY_TEMPLATE_MISSING.getCode()) {
                    throw business;
                }
                throw new BusinessException(PortalErrorCode.NOTIFY_TEMPLATE_MISSING, e);
            }
        }
        if (title == null || title.isBlank() || title.length() > 256
                || content == null || content.isBlank() || content.length() > 4096) {
            throw new BusinessException(PortalErrorCode.NOTIFY_CONTENT_INVALID);
        }
        if (title.equals(cmd.title()) && content.equals(cmd.content())) {
            return cmd;
        }
        return new NotifySendCmd(cmd.category(), cmd.channel(), cmd.templateCode(), title, content,
                cmd.params(), cmd.userIds(), cmd.mentionedUserIds(), cmd.receiverAddress(),
                cmd.bizType(), cmd.bizId(), cmd.link(), cmd.priority(), cmd.idempotencyKey(), cmd.sourceEventId());
    }

    private String normalizeChannel(String channel) {
        String value = channel == null || channel.isBlank() ? "SITE" : channel.trim().toUpperCase(Locale.ROOT);
        if (!CHANNELS.contains(value)) {
            throw new BusinessException(PortalErrorCode.NOTIFY_CHANNEL_UNSUPPORTED);
        }
        return value;
    }

    private String normalizeOptionalChannel(String channel) {
        if (channel == null || channel.isBlank()) {
            return null;
        }
        String value = channel.trim().toUpperCase(Locale.ROOT);
        if (!CHANNELS.contains(value) && !"SITE".equals(value)) {
            throw new BusinessException(PortalErrorCode.NOTIFY_CHANNEL_UNSUPPORTED);
        }
        return value;
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String value = status.trim().toUpperCase(Locale.ROOT);
        if (!List.of("PENDING", "SENDING", "SENT", "FAILED", "SKIPPED").contains(value)) {
            throw new BusinessException(PortalErrorCode.NOTIFY_TASK_STATUS_INVALID);
        }
        return value;
    }

    private static String requireIdempotencyKey(String key) {
        if (key == null || key.isBlank() || key.length() > 128) {
            throw new BusinessException(PortalErrorCode.NOTIFY_IDEMPOTENCY_REQUIRED);
        }
        return key.trim();
    }

    private static String deriveKey(String base, String suffix) {
        String tail = ":" + suffix;
        return (base.length() + tail.length() > 128
                ? base.substring(0, 128 - tail.length()) : base) + tail;
    }

    private int maxRecipients() {
        return Math.min(Math.max(1, properties.getNotify().getMaxRecipientsPerSend()), 500);
    }

    private void recordSkipAudit(NotifyTaskEntity task) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("taskId", task.getId());
        details.put("channel", task.getChannel());
        details.put("lastError", task.getLastError());
        auditApi.record(new AuditEventCmd(java.util.UUID.randomUUID(), "portal_notify:" + task.getId(),
                Instant.now(), task.getReceiverUserId(), null, null, "portal", AuditAction.UPDATE,
                "PORTAL_NOTIFY_TASK", String.valueOf(task.getId()),
                "通知任务SKIPPED", null, details, AuditResult.FAILURE, null,
                null, null, null, null, null, null, AuditSource.ASYNC));
    }

    private NotifyTaskDTO toDto(NotifyTaskEntity entity) {
        return new NotifyTaskDTO(entity.getId(), entity.getChannel(), entity.getTemplateCode(),
                entity.getTitle(), entity.getReceiverUserId(), maskAddress(entity.getChannel(),
                        entity.getReceiverAddress()), entity.getStatus(),
                entity.getAttempts() == null ? 0 : entity.getAttempts(),
                entity.getMaxAttempts() == null ? 3 : entity.getMaxAttempts(),
                entity.getNextRetryAt(), entity.getSentAt(), entity.getLastError(), entity.getCreatedAt());
    }

    private static String maskAddress(String channel, String address) {
        if (address == null || address.isBlank()) {
            return null;
        }
        return switch (channel) {
            case "EMAIL" -> address.contains("@") ? SensitiveUtils.maskEmail(address) : "***";
            case "SMS" -> address.length() >= 7 ? SensitiveUtils.maskMobile(address) : "***";
            default -> "***";
        };
    }

    private record Recipient(Long userId, String address) {
    }
}
