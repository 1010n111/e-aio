package com.eaio.oa.todo;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.approval.api.ApprovalApi;
import com.eaio.approval.api.dto.ApprovalTaskDTO;
import com.eaio.approval.api.dto.ApprovalTaskQuery;
import com.eaio.common.api.PageResult;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.TodoApi;
import com.eaio.oa.api.dto.ExternalTodoCmd;
import com.eaio.oa.api.dto.TodoCountDTO;
import com.eaio.oa.api.dto.TodoDTO;
import com.eaio.oa.api.dto.TodoQuery;
import com.eaio.oa.support.OaProperties;
import com.eaio.common.exception.BusinessException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class TodoAggregator implements TodoApi {

    public static final String SOURCE_APPROVAL = "APPROVAL";

    private final TodoMapper todoMapper;
    private final TodoService todoService;
    private final ApprovalApi approvalApi;
    private final TenantCtxProvider tenantCtxProvider;
    private final OaProperties properties;

    public TodoAggregator(TodoMapper todoMapper, TodoService todoService, ApprovalApi approvalApi,
            TenantCtxProvider tenantCtxProvider, OaProperties properties) {
        this.todoMapper = todoMapper;
        this.todoService = todoService;
        this.approvalApi = approvalApi;
        this.tenantCtxProvider = tenantCtxProvider;
        this.properties = properties;
    }

    @Override
    public PageResult<TodoDTO> getMyTodos(TodoQuery query) {
        long userId = requireUserId();
        TodoQuery effective = query == null ? new TodoQuery(null, null, null, 1, 10) : query;
        String status = isBlank(effective.status()) ? TodoService.STATUS_PENDING : effective.status();
        String sourceType = isBlank(effective.sourceType()) ? null : effective.sourceType();
        String keyword = isBlank(effective.keyword()) ? null : effective.keyword().trim();
        int pageNum = effective.pageNum() <= 0 ? 1 : effective.pageNum();
        int pageSize = effective.pageSize() <= 0 ? 10 : Math.min(effective.pageSize(), 100);

        List<Entry> merged = new ArrayList<>();
        List<Todo> own = loadOwn(userId, status, sourceType, keyword);
        for (Todo todo : own) {
            merged.add(new Entry(toDto(todo), todo.getCreatedAt()));
        }

        long total = own.size();
        boolean includeApproval = TodoService.STATUS_PENDING.equals(status)
                && (sourceType == null || SOURCE_APPROVAL.equals(sourceType));
        if (includeApproval) {
            int limit = Math.min(Math.max(properties.getTodo().getApprovalPreviewLimit(), 1), 50);
            PageResult<ApprovalTaskDTO> page = approvalApi.getPending(
                    new ApprovalTaskQuery(null, keyword, null, null, null, null, 1, limit));
            List<ApprovalTaskDTO> records = page == null || page.getRecords() == null
                    ? List.of() : page.getRecords();
            long approvalTotal = page == null ? 0L : page.getTotal();
            boolean truncated = approvalTotal > records.size();
            for (ApprovalTaskDTO task : records) {
                if (keyword != null && (task.title() == null
                        || !task.title().toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT)))) {
                    continue;
                }
                merged.add(new Entry(toApprovalDto(task, truncated), null));
            }
            total += keyword == null ? approvalTotal : merged.stream()
                    .filter(entry -> SOURCE_APPROVAL.equals(entry.dto().sourceType())).count();
        }

        merged.sort(Comparator
                .comparing((Entry entry) -> entry.dto().dueAt(), Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Entry::createdAt, Comparator.nullsLast(Comparator.reverseOrder())));
        int from = Math.min((pageNum - 1) * pageSize, merged.size());
        int to = Math.min(from + pageSize, merged.size());
        List<TodoDTO> records = merged.subList(from, to).stream().map(Entry::dto).toList();
        return PageResult.from(pageNum, pageSize, total, records);
    }

    @Override
    public List<TodoCountDTO> getCounts() {
        long userId = requireUserId();
        List<TodoCountDTO> counts = new ArrayList<>(todoService.ownPendingCounts(userId));
        PageResult<ApprovalTaskDTO> page = approvalApi.getPending(
                new ApprovalTaskQuery(null, null, null, null, null, null, 1, 1));
        counts.add(new TodoCountDTO(SOURCE_APPROVAL, page == null ? 0L : page.getTotal()));
        return counts;
    }

    @Override
    public long createExternal(ExternalTodoCmd cmd) {
        return todoService.createExternal(cmd);
    }

    @Override
    public void complete(String sourceType, String sourceId) {
        todoService.completeForUser(requireUserId(), sourceType, sourceId);
    }

    @Override
    public void cancel(String sourceType, String sourceId) {
        todoService.cancelForUser(requireUserId(), sourceType, sourceId);
    }

    private List<Todo> loadOwn(long userId, String status, String sourceType, String keyword) {
        LambdaQueryWrapper<Todo> wrapper = new LambdaQueryWrapper<Todo>()
                .eq(Todo::getUserId, userId)
                .eq(Todo::getStatus, status);
        if (sourceType != null) {
            wrapper.eq(Todo::getSourceType, sourceType);
        }
        if (keyword != null) {
            wrapper.apply("title LIKE {0} ESCAPE '\\'", "%" + escapeLike(keyword) + "%");
        }
        wrapper.orderByAsc(Todo::getDueAt);
        return todoMapper.selectList(wrapper);
    }

    private TodoDTO toDto(Todo todo) {
        return new TodoDTO(todo.getId(), todo.getSourceType(), todo.getSourceId(), todo.getTitle(),
                todo.getContent(), todo.getLink(), todo.getBizType(), todo.getBizId(), todo.getPriority(),
                todo.getDueAt(), todo.getStatus(), todo.getCompletedAt(), false);
    }

    private TodoDTO toApprovalDto(ApprovalTaskDTO task, boolean truncated) {
        String link = isBlank(task.bizUrl()) ? "/approval/todo?id=" + task.taskId() : task.bizUrl();
        Long bizId = parseLong(task.bizId());
        return new TodoDTO(task.taskId(), SOURCE_APPROVAL, String.valueOf(task.taskId()), task.title(), null,
                link, task.bizType(), bizId, "NORMAL", task.dueAt(), TodoService.STATUS_PENDING, null, truncated);
    }

    private long requireUserId() {
        return tenantCtxProvider.current().map(TenantContext::userId)
                .orElseThrow(() -> new BusinessException(OaErrorCode.TODO_ACCESS_DENIED));
    }

    private static Long parseLong(String value) {
        if (isBlank(value)) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public static String escapeLike(String keyword) {
        return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record Entry(TodoDTO dto, Instant createdAt) {
    }
}
