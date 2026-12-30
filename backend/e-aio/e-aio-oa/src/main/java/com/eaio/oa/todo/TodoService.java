package com.eaio.oa.todo;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.ExternalTodoCmd;
import com.eaio.oa.api.dto.TodoCountDTO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class TodoService {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_DONE = "DONE";
    public static final String STATUS_CANCELLED = "CANCELLED";
    private static final Set<String> SOURCE_TYPES = Set.of("SCHEDULE", "MEETING", "DOC", "KNOWLEDGE",
            "PORTAL_HANDOVER", "EXTERNAL");
    private static final Set<String> EXTERNAL_SOURCES = Set.of("PORTAL_HANDOVER", "EXTERNAL");
    private static final Set<String> PRIORITIES = Set.of("LOW", "NORMAL", "HIGH", "URGENT");

    private final TodoMapper todoMapper;
    private final IdGenerator idGenerator;
    private final UserApi userApi;
    private final TenantCtxProvider tenantCtxProvider;

    public TodoService(TodoMapper todoMapper, IdGenerator idGenerator, UserApi userApi,
            TenantCtxProvider tenantCtxProvider) {
        this.todoMapper = todoMapper;
        this.idGenerator = idGenerator;
        this.userApi = userApi;
        this.tenantCtxProvider = tenantCtxProvider;
    }

    @Transactional
    public long create(long userId, String sourceType, String sourceId, String title, String content, String link,
            String bizType, Long bizId, String priority, Instant dueAt) {
        if (userId <= 0 || !SOURCE_TYPES.contains(sourceType) || isBlank(sourceId) || isBlank(title)
                || title.length() > 256) {
            throw new BusinessException(OaErrorCode.TODO_SOURCE_INVALID);
        }
        String normalizedPriority = priority == null || priority.isBlank() ? "NORMAL" : priority;
        if (!PRIORITIES.contains(normalizedPriority)) {
            throw new BusinessException(OaErrorCode.TODO_SOURCE_INVALID);
        }
        Todo existing = findByUserAndSource(userId, sourceType, sourceId);
        if (existing != null) {
            return existing.getId();
        }
        Instant now = Instant.now();
        Todo todo = new Todo();
        todo.setId(idGenerator.nextId());
        todo.setUserId(userId);
        todo.setSourceType(sourceType);
        todo.setSourceId(sourceId);
        todo.setTitle(title);
        todo.setContent(truncate(content, 1024));
        todo.setLink(truncate(link, 512));
        todo.setBizType(truncate(bizType, 64));
        todo.setBizId(bizId);
        todo.setPriority(normalizedPriority);
        todo.setDueAt(dueAt);
        todo.setStatus(STATUS_PENDING);
        todo.setCreatedAt(now);
        todo.setCreatedBy(userId);
        todo.setUpdatedAt(now);
        todo.setUpdatedBy(userId);
        todo.setVersion(0);
        todo.setDeleted(false);
        try {
            todoMapper.insert(todo);
            return todo.getId();
        } catch (DuplicateKeyException ex) {
            Todo duplicate = findByUserAndSource(userId, sourceType, sourceId);
            if (duplicate == null) {
                throw new BusinessException(OaErrorCode.TODO_SOURCE_DUPLICATE);
            }
            return duplicate.getId();
        }
    }

    @Transactional
    public long createExternal(ExternalTodoCmd cmd) {
        if (cmd == null || !EXTERNAL_SOURCES.contains(cmd.sourceType()) || isBlank(cmd.sourceId())
                || isBlank(cmd.title()) || cmd.title().length() > 256 || cmd.userId() == null) {
            throw new BusinessException(OaErrorCode.TODO_SOURCE_INVALID);
        }
        if (userApi.get(cmd.userId()).isEmpty()) {
            throw new BusinessException(OaErrorCode.TODO_SOURCE_INVALID);
        }
        return create(cmd.userId(), cmd.sourceType(), cmd.sourceId(), cmd.title(), cmd.content(), cmd.link(),
                cmd.bizType(), cmd.bizId(), cmd.priority(), cmd.dueAt());
    }

    @Transactional(readOnly = true)
    public Todo findByUserAndSource(long userId, String sourceType, String sourceId) {
        return todoMapper.selectOne(new LambdaQueryWrapper<Todo>()
                .eq(Todo::getUserId, userId)
                .eq(Todo::getSourceType, sourceType)
                .eq(Todo::getSourceId, sourceId));
    }

    @Transactional
    public void completeForUser(long userId, String sourceType, String sourceId) {
        transition(userId, sourceType, sourceId, STATUS_DONE);
    }

    @Transactional
    public void cancelForUser(long userId, String sourceType, String sourceId) {
        transition(userId, sourceType, sourceId, STATUS_CANCELLED);
    }

    private void transition(long userId, String sourceType, String sourceId, String target) {
        if (isBlank(sourceType) || isBlank(sourceId)) {
            throw new BusinessException(OaErrorCode.TODO_SOURCE_INVALID);
        }
        Todo todo = findByUserAndSource(userId, sourceType, sourceId);
        if (todo == null) {
            Long others = todoMapper.selectCount(new LambdaQueryWrapper<Todo>()
                    .eq(Todo::getSourceType, sourceType)
                    .eq(Todo::getSourceId, sourceId));
            if (others != null && others > 0) {
                throw new BusinessException(OaErrorCode.TODO_ACCESS_DENIED);
            }
            throw new BusinessException(OaErrorCode.TODO_NOT_FOUND);
        }
        if (target.equals(todo.getStatus())) {
            return;
        }
        if (!STATUS_PENDING.equals(todo.getStatus())) {
            throw new BusinessException(OaErrorCode.TODO_STATUS_INVALID);
        }
        Instant now = Instant.now();
        todo.setStatus(target);
        todo.setCompletedAt(now);
        todo.setUpdatedAt(now);
        todo.setUpdatedBy(userId);
        todoMapper.updateById(todo);
    }

    @Transactional(readOnly = true)
    public List<Todo> listPendingForUser(long userId) {
        return todoMapper.selectList(new LambdaQueryWrapper<Todo>()
                .eq(Todo::getUserId, userId)
                .eq(Todo::getStatus, STATUS_PENDING));
    }

    public List<TodoCountDTO> ownPendingCounts(long userId) {
        Map<String, Long> grouped = listPendingForUser(userId).stream()
                .collect(Collectors.groupingBy(Todo::getSourceType, Collectors.counting()));
        return grouped.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> new TodoCountDTO(entry.getKey(), entry.getValue()))
                .toList();
    }

    public long currentUserOrDeny() {
        return tenantCtxProvider.current().map(TenantContext::userId)
                .orElseThrow(() -> new BusinessException(OaErrorCode.TODO_ACCESS_DENIED));
    }

    @Transactional
    public int cleanupExpired(int retentionDays) {
        int days = Math.max(retentionDays, 1);
        return todoMapper.deleteExpired(Instant.now().minusSeconds(days * 86400L));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
