package com.eaio.approval.application.center;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.eaio.approval.api.ApprovalErrorCode;
import com.eaio.approval.api.dto.ApprovalDetailDTO;
import com.eaio.approval.api.dto.ApprovalInstanceDTO;
import com.eaio.approval.api.dto.ApprovalInstanceQuery;
import com.eaio.approval.api.dto.ApprovalTaskDTO;
import com.eaio.approval.api.dto.ApprovalTaskQuery;
import com.eaio.approval.api.dto.ApprovalTimelineItem;
import com.eaio.approval.application.ApprovalAccessChecker;
import com.eaio.approval.application.record.ApprovalRecordService;
import com.eaio.approval.domain.record.ApprovalRecord;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.workflow.api.FormApi;
import com.eaio.workflow.api.ProcessApi;
import com.eaio.workflow.api.TaskApi;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.api.dto.FormDataDTO;
import com.eaio.workflow.api.dto.FormTemplateDTO;
import com.eaio.workflow.api.dto.ProcessActionDTO;
import com.eaio.workflow.api.dto.ProcessInstanceDTO;
import com.eaio.workflow.api.dto.ProcessInstanceQuery;
import com.eaio.workflow.api.dto.TaskDTO;
import com.eaio.workflow.api.dto.TaskQuery;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class ApprovalCenterService {

    public static final String SOURCE = "APPROVAL";

    private final ApprovalAccessChecker accessChecker;
    private final ApprovalRecordService recordService;
    private final TaskApi taskApi;
    private final ProcessApi processApi;
    private final FormApi formApi;
    private final ObjectProvider<UserApi> userApiProvider;
    private final TenantCtxProvider tenantCtxProvider;

    public ApprovalCenterService(ApprovalAccessChecker accessChecker, ApprovalRecordService recordService,
            TaskApi taskApi, ProcessApi processApi, FormApi formApi, ObjectProvider<UserApi> userApiProvider,
            TenantCtxProvider tenantCtxProvider) {
        this.accessChecker = accessChecker;
        this.recordService = recordService;
        this.taskApi = taskApi;
        this.processApi = processApi;
        this.formApi = formApi;
        this.userApiProvider = userApiProvider;
        this.tenantCtxProvider = tenantCtxProvider;
    }

    @Transactional(readOnly = true)
    public PageResult<ApprovalTaskDTO> getPending(ApprovalTaskQuery query) {
        return queryTasks(query, true);
    }

    @Transactional(readOnly = true)
    public PageResult<ApprovalTaskDTO> getDone(ApprovalTaskQuery query) {
        return queryTasks(query, false);
    }

    private PageResult<ApprovalTaskDTO> queryTasks(ApprovalTaskQuery query, boolean pending) {
        TenantContext ctx = tenantCtxProvider.require();
        int pageNum = query == null || query.pageNum() <= 0 ? 1 : query.pageNum();
        int pageSize = query == null || query.pageSize() <= 0 ? 10 : Math.min(query.pageSize(), 200);
        Long assigneeId = accessChecker.hasTaskAllAuthority() ? null : ctx.userId();
        TaskQuery taskQuery;
        if (query == null) {
            taskQuery = new TaskQuery(null, null, null, SOURCE, assigneeId, null, null, null, null, null,
                    pageNum, pageSize);
        } else {
            taskQuery = new TaskQuery(trimToNull(query.bizType()), null, null, SOURCE, assigneeId,
                    query.orgId(), trimToNull(query.title()), query.overdueOnly(), query.createdFrom(),
                    query.createdTo(), pageNum, pageSize);
        }
        PageResult<TaskDTO> page = pending ? taskApi.getPending(taskQuery) : taskApi.getDone(taskQuery);
        List<ApprovalTaskDTO> records = page == null || page.getRecords() == null ? List.of()
                : page.getRecords().stream().map(ApprovalCenterService::toTaskDto).toList();
        long total = page == null ? 0 : page.getTotal();
        return PageResult.from(pageNum, pageSize, total, records);
    }

    @Transactional(readOnly = true)
    public PageResult<ApprovalInstanceDTO> getInitiated(ApprovalInstanceQuery query) {
        TenantContext ctx = tenantCtxProvider.require();
        int pageNum = query == null || query.pageNum() <= 0 ? 1 : query.pageNum();
        int pageSize = query == null || query.pageSize() <= 0 ? 10 : Math.min(query.pageSize(), 200);
        Long initiatorId = accessChecker.hasInstanceAllAuthority() ? null : ctx.userId();
        ProcessInstanceQuery instanceQuery;
        if (query == null) {
            instanceQuery = new ProcessInstanceQuery(null, null, null, null, initiatorId, null, SOURCE, null,
                    null, null, pageNum, pageSize);
        } else {
            instanceQuery = new ProcessInstanceQuery(trimToNull(query.bizType()), null, null,
                    trimToNull(query.status()), initiatorId, null, SOURCE, trimToNull(query.title()),
                    query.startedFrom(), query.startedTo(), pageNum, pageSize);
        }
        PageResult<ProcessInstanceDTO> page = processApi.getPage(instanceQuery);
        List<ApprovalInstanceDTO> records = page == null || page.getRecords() == null ? List.of()
                : page.getRecords().stream().map(ApprovalCenterService::toInstanceDto).toList();
        long total = page == null ? 0 : page.getTotal();
        return PageResult.from(pageNum, pageSize, total, records);
    }

    @Transactional(readOnly = true)
    public ApprovalDetailDTO getDetail(long instanceId) {
        TenantContext ctx = tenantCtxProvider.require();
        ProcessInstanceDTO instance = loadInstance(instanceId);
        if (!SOURCE.equals(instance.source())) {
            throw new BusinessException(ApprovalErrorCode.APR_INSTANCE_NOT_FOUND, "审批实例不存在: " + instanceId);
        }
        List<TaskDTO> tasks = loadTasks(instanceId);
        List<ApprovalRecord> records = loadRecords(instanceId);
        requireViewable(instance, tasks, records, ctx);
        List<ProcessActionDTO> actions = loadActions(instanceId);
        List<ApprovalTimelineItem> timeline = mergeTimeline(tasks, records, actions);

        List<FormDataDTO> formData = new ArrayList<>();
        Set<String> nodeKeys = new LinkedHashSet<>();
        nodeKeys.add("START");
        for (TaskDTO task : tasks) {
            if (task.nodeKey() != null && !task.nodeKey().isBlank()) {
                nodeKeys.add(task.nodeKey());
            }
        }
        for (String nodeKey : nodeKeys) {
            FormDataDTO data = formApi.getData(instanceId, nodeKey);
            if (data != null) {
                formData.add(data);
            }
        }
        FormTemplateDTO template = null;
        Long templateId = formData.stream().map(FormDataDTO::formTemplateId).filter(Objects::nonNull)
                .findFirst().orElse(null);
        if (templateId != null) {
            try {
                template = formApi.getTemplate(templateId);
            } catch (BusinessException ex) {
                if (ex.getCode() != WorkflowErrorCode.WF_FORM_TEMPLATE_NOT_FOUND.getCode()) {
                    throw ex;
                }
            }
        }
        String ruleCode = resolveRuleCode(records);
        return new ApprovalDetailDTO(toInstanceDto(instance),
                tasks.stream().map(ApprovalCenterService::toTaskDto).toList(), timeline, template, formData,
                ruleCode, instance.defKey());
    }

    @Transactional(readOnly = true)
    public List<ApprovalTimelineItem> getTimeline(long instanceId) {
        TenantContext ctx = tenantCtxProvider.require();
        ProcessInstanceDTO instance = loadInstance(instanceId);
        if (!SOURCE.equals(instance.source())) {
            throw new BusinessException(ApprovalErrorCode.APR_INSTANCE_NOT_FOUND,
                    "审批实例不存在: " + instanceId);
        }
        List<TaskDTO> tasks = loadTasks(instanceId);
        List<ApprovalRecord> records = loadRecords(instanceId);
        requireViewable(instance, tasks, records, ctx);
        return mergeTimeline(tasks, records, loadActions(instanceId));
    }

    private ProcessInstanceDTO loadInstance(long instanceId) {
        try {
            ProcessInstanceDTO instance = processApi.get(instanceId);
            if (instance == null) {
                throw new BusinessException(ApprovalErrorCode.APR_INSTANCE_NOT_FOUND, "审批实例不存在: " + instanceId);
            }
            return instance;
        } catch (BusinessException ex) {
            if (ex.getCode() == WorkflowErrorCode.WF_INSTANCE_NOT_FOUND.getCode()) {
                throw new BusinessException(ApprovalErrorCode.APR_INSTANCE_NOT_FOUND, "审批实例不存在: " + instanceId, ex);
            }
            if (ex.getCode() == ErrorCode.FORBIDDEN.getCode()) {
                throw new BusinessException(ApprovalErrorCode.APR_VIEW_DENIED, "无权查看该审批实例: " + instanceId, ex);
            }
            throw ex;
        }
    }

    private List<TaskDTO> loadTasks(long instanceId) {
        try {
            List<TaskDTO> tasks = taskApi.getByInstance(instanceId);
            return tasks == null ? List.of() : tasks;
        } catch (BusinessException ex) {
            if (ex.getCode() == WorkflowErrorCode.WF_INSTANCE_NOT_FOUND.getCode()) {
                throw new BusinessException(ApprovalErrorCode.APR_INSTANCE_NOT_FOUND,
                        "审批实例不存在: " + instanceId, ex);
            }
            if (ex.getCode() == ErrorCode.FORBIDDEN.getCode()) {
                throw new BusinessException(ApprovalErrorCode.APR_VIEW_DENIED, "无权查看该审批实例: " + instanceId, ex);
            }
            throw ex;
        }
    }

    private List<ApprovalRecord> loadRecords(long instanceId) {
        List<ApprovalRecord> records = recordService.listByInstance(instanceId);
        return records == null ? List.of() : records;
    }

    private List<ProcessActionDTO> loadActions(long instanceId) {
        try {
            List<ProcessActionDTO> actions = processApi.getTimeline(instanceId);
            return actions == null ? List.of() : actions;
        } catch (BusinessException ex) {
            if (ex.getCode() == WorkflowErrorCode.WF_INSTANCE_NOT_FOUND.getCode()) {
                throw new BusinessException(ApprovalErrorCode.APR_INSTANCE_NOT_FOUND,
                        "审批实例不存在: " + instanceId, ex);
            }
            if (ex.getCode() == ErrorCode.FORBIDDEN.getCode()) {
                throw new BusinessException(ApprovalErrorCode.APR_VIEW_DENIED, "无权查看该审批实例: " + instanceId, ex);
            }
            throw ex;
        }
    }

    private void requireViewable(ProcessInstanceDTO instance, List<TaskDTO> tasks,
            List<ApprovalRecord> records, TenantContext ctx) {
        if (ctx.superAdmin()) {
            return;
        }
        Long me = ctx.userId();
        if (me.equals(instance.initiatorId())) {
            return;
        }
        if (tasks.stream().anyMatch(t -> me.equals(t.assigneeId()))) {
            return;
        }
        if (records.stream().anyMatch(r -> me.equals(r.getOperatorId()))) {
            return;
        }
        if (accessChecker.hasInstanceAllAuthority() && accessChecker.orgInSubtree(instance.orgId(), ctx)) {
            return;
        }
        throw new BusinessException(ApprovalErrorCode.APR_VIEW_DENIED, "无权查看该审批实例: " + instance.id());
    }

    private static String resolveRuleCode(List<ApprovalRecord> records) {
        for (ApprovalRecord record : records) {
            if (!"SUBMIT".equals(record.getAction()) || record.getDetail() == null
                    || record.getDetail().isBlank()) {
                continue;
            }
            Map<String, Object> detail = parseMap(record.getDetail());
            if (detail != null && detail.get("ruleCode") != null) {
                return String.valueOf(detail.get("ruleCode"));
            }
        }
        return null;
    }

    private List<ApprovalTimelineItem> mergeTimeline(List<TaskDTO> tasks, List<ApprovalRecord> records,
            List<ProcessActionDTO> actions) {
        Map<String, String> nodeNames = new HashMap<>();
        for (TaskDTO task : tasks) {
            if (task.nodeKey() != null && task.nodeName() != null) {
                nodeNames.putIfAbsent(task.nodeKey(), task.nodeName());
            }
        }
        for (ApprovalRecord record : records) {
            if (record.getNodeKey() != null && record.getNodeName() != null) {
                nodeNames.putIfAbsent(record.getNodeKey(), record.getNodeName());
            }
        }

        List<RawItem> items = new ArrayList<>();
        Map<String, Integer> recordActionCounts = new HashMap<>();
        for (ApprovalRecord record : records) {
            items.add(new RawItem(record.getId(), record.getNodeKey(),
                    record.getNodeName() != null ? record.getNodeName()
                            : nodeNames.get(record.getNodeKey()),
                    record.getAction(), record.getOperatorId(),
                    record.getComment(), parseAttachments(record.getAttachmentIds()),
                    parseMap(record.getFormSnapshot()), record.getCreatedAt(), "APPROVAL_RECORD"));
            recordActionCounts.merge(actionKey(record.getAction(), record.getNodeKey(), record.getOperatorId()),
                    1, Integer::sum);
        }

        boolean hasSubmitRecord = records.stream().anyMatch(r -> "SUBMIT".equals(r.getAction()));
        boolean hasFinalRecord = records.stream()
                .anyMatch(r -> "APPROVE".equals(r.getAction()) || "REJECT".equals(r.getAction()));
        for (ProcessActionDTO action : actions) {
            if ("START".equals(action.action()) && hasSubmitRecord) {
                continue;
            }
            if ("COMPLETE".equals(action.action()) && hasFinalRecord) {
                continue;
            }
            String key = actionKey(action.action(), action.nodeKey(), action.operatorId());
            Integer remaining = recordActionCounts.get(key);
            if (remaining != null && remaining > 0) {
                recordActionCounts.put(key, remaining - 1);
                continue;
            }
            Map<String, Object> detail = action.detail();
            List<Long> attachments = extractIds(detail == null ? null : detail.get("attachmentIds"));
            Map<String, Object> formSnapshot = detail != null && detail.get("formData") instanceof Map<?, ?> map
                    ? castMap(map) : null;
            items.add(new RawItem(action.id(), action.nodeKey(),
                    actionNodeName(action.action(), action.nodeKey(), nodeNames),
                    action.action(), action.operatorId(), action.comment(), attachments, formSnapshot,
                    action.createdAt(), "PROCESS_ACTION"));
        }

        items.sort(Comparator.comparing((RawItem i) -> i.occurredAt,
                Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(i -> i.id, Comparator.nullsFirst(Comparator.naturalOrder())));

        Map<Long, String> operatorNames = resolveUserNames(items.stream().map(i -> i.operatorId).toList());
        List<ApprovalTimelineItem> timeline = new ArrayList<>(items.size());
        int seq = 1;
        for (RawItem item : items) {
            timeline.add(new ApprovalTimelineItem(seq++, item.nodeKey, item.nodeName, item.action,
                    item.operatorId, operatorNames.get(item.operatorId), item.comment, item.attachments,
                    item.formSnapshot, item.occurredAt, item.origin));
        }
        return timeline;
    }

    private Map<Long, String> resolveUserNames(Collection<Long> userIds) {
        Set<Long> ids = new LinkedHashSet<>();
        for (Long id : userIds) {
            if (id != null) {
                ids.add(id);
            }
        }
        Map<Long, String> names = new LinkedHashMap<>();
        if (ids.isEmpty()) {
            return names;
        }
        UserApi userApi = userApiProvider.getIfAvailable();
        if (userApi == null) {
            return names;
        }
        try {
            List<UserBriefDTO> users = userApi.batchGet(ids);
            if (users != null) {
                for (UserBriefDTO user : users) {
                    if (user == null || user.id() == null) {
                        continue;
                    }
                    String name = firstNonBlank(user.realName(), user.nickname(), user.username());
                    if (name != null) {
                        names.put(user.id(), name);
                    }
                }
            }
        } catch (RuntimeException ignored) {
            return names;
        }
        return names;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static String actionKey(String action, String nodeKey, Long operatorId) {
        return (action == null ? "" : action) + "|" + (nodeKey == null ? "" : nodeKey) + "|"
                + (operatorId == null ? "" : operatorId);
    }

    private static String actionNodeName(String action, String nodeKey, Map<String, String> nodeNames) {
        if (nodeKey != null && nodeNames.get(nodeKey) != null) {
            return nodeNames.get(nodeKey);
        }
        if (action == null) {
            return null;
        }
        return switch (action) {
            case "START" -> "提交";
            case "COMPLETE" -> "完成";
            case "TERMINATE" -> "终止";
            case "WITHDRAW" -> "撤回";
            case "URGE" -> "催办";
            case "REMIND" -> "超时提醒";
            case "ESCALATE" -> "超时升级";
            case "TRANSFER" -> "转办";
            case "ADD_SIGN" -> "加签";
            case "APPROVE" -> "同意";
            case "REJECT" -> "驳回";
            default -> null;
        };
    }

    private static List<Long> parseAttachments(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<Long> ids = com.eaio.common.json.JsonUtils.toList(json, Long.class);
            return ids == null ? List.of() : ids;
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    private static List<Long> extractIds(Object value) {
        if (!(value instanceof Collection<?> collection)) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        for (Object item : collection) {
            Long parsed = parseLongOrNull(item);
            if (parsed != null) {
                ids.add(parsed);
            }
        }
        return ids;
    }

    private static Long parseLongOrNull(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Map<String, Object> parseMap(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            Map<String, Object> map = com.eaio.common.json.JsonUtils.toMap(json);
            return map == null ? null : new LinkedHashMap<>(map);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static Map<String, Object> castMap(Map<?, ?> map) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() != null) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        return result;
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static ApprovalTaskDTO toTaskDto(TaskDTO t) {
        return new ApprovalTaskDTO(t.id(), t.instanceId(), t.nodeKey(), t.nodeName(), t.status(), t.action(),
                t.dueAt(), t.completedAt(), t.bizType(), t.bizId(), t.title(), t.summary(), t.bizUrl(),
                t.initiatorId(), t.orgId(), t.source());
    }

    private static ApprovalInstanceDTO toInstanceDto(ProcessInstanceDTO i) {
        return new ApprovalInstanceDTO(i.id(), i.bizType(), i.bizId(), i.title(), i.orgId(), i.initiatorId(),
                i.status(), i.result(), i.currentNodeName(), i.startedAt(), i.endedAt());
    }

    private static final class RawItem {
        private final Long id;
        private final String nodeKey;
        private final String nodeName;
        private final String action;
        private final Long operatorId;
        private final String comment;
        private final List<Long> attachments;
        private final Map<String, Object> formSnapshot;
        private final Instant occurredAt;
        private final String origin;

        private RawItem(Long id, String nodeKey, String nodeName, String action, Long operatorId, String comment,
                List<Long> attachments, Map<String, Object> formSnapshot, Instant occurredAt, String origin) {
            this.id = id;
            this.nodeKey = nodeKey;
            this.nodeName = nodeName;
            this.action = action;
            this.operatorId = operatorId;
            this.comment = comment;
            this.attachments = attachments;
            this.formSnapshot = formSnapshot;
            this.occurredAt = occurredAt;
            this.origin = origin;
        }
    }
}
