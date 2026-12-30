package com.eaio.oa.schedule;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.ScheduleCalendarQuery;
import com.eaio.oa.api.dto.ScheduleConflictDTO;
import com.eaio.oa.api.dto.ScheduleDTO;
import com.eaio.oa.api.dto.SchedulePageQuery;
import com.eaio.oa.api.dto.ScheduleParticipantDTO;
import com.eaio.oa.api.dto.ScheduleRespondCmd;
import com.eaio.oa.api.dto.ScheduleSaveCmd;
import com.eaio.oa.support.OaAuditSupport;
import com.eaio.oa.support.OaProperties;
import com.eaio.oa.todo.TodoAggregator;
import com.eaio.oa.todo.TodoService;
import com.eaio.audit.api.AuditAction;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class ScheduleService {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_CANCELLED = "CANCELLED";
    public static final String SOURCE_MEETING = "MEETING";
    private static final Set<String> VISIBILITIES = Set.of("PRIVATE", "TEAM", "ORG");
    private static final Set<String> RESPONSES = Set.of("ACCEPTED", "DECLINED", "TENTATIVE");
    private static final long MAX_SPAN_DAYS = 31L;
    private static final long MAX_CALENDAR_SPAN_DAYS = 366L;
    private static final int MAX_REMINDER_MINUTES = 10080;
    private static final long REMINDER_SCAN_WINDOW_MINUTES = MAX_REMINDER_MINUTES;

    private final ScheduleMapper scheduleMapper;
    private final ScheduleParticipantMapper participantMapper;
    private final UserApi userApi;
    private final TenantCtxProvider tenantCtxProvider;
    private final IdGenerator idGenerator;
    private final OaProperties properties;
    private final TodoService todoService;
    private final OaAuditSupport auditSupport;

    public ScheduleService(ScheduleMapper scheduleMapper, ScheduleParticipantMapper participantMapper,
            UserApi userApi, TenantCtxProvider tenantCtxProvider, IdGenerator idGenerator,
            OaProperties properties, TodoService todoService, OaAuditSupport auditSupport) {
        this.scheduleMapper = scheduleMapper;
        this.participantMapper = participantMapper;
        this.userApi = userApi;
        this.tenantCtxProvider = tenantCtxProvider;
        this.idGenerator = idGenerator;
        this.properties = properties;
        this.todoService = todoService;
        this.auditSupport = auditSupport;
    }

    @Transactional(readOnly = true)
    public PageResult<ScheduleDTO> page(SchedulePageQuery query) {
        long userId = requireUserId();
        SchedulePageQuery effective = query == null
                ? new SchedulePageQuery(null, null, null, 1, 10) : query;
        int pageNum = effective.pageNum() <= 0 ? 1 : effective.pageNum();
        int pageSize = effective.pageSize() <= 0 ? 10 : Math.min(effective.pageSize(), 100);
        LambdaQueryWrapper<Schedule> wrapper = new LambdaQueryWrapper<>();
        applyVisibility(wrapper, userId, currentOrgId(), effective.scope());
        if (hasText(effective.status())) {
            wrapper.eq(Schedule::getStatus, effective.status().trim());
        }
        String keyword = escapeKeyword(effective.keyword());
        if (keyword != null) {
            wrapper.and(k -> k.apply("title LIKE {0} ESCAPE '\\'", "%" + keyword + "%")
                    .or().apply("description LIKE {0} ESCAPE '\\'", "%" + keyword + "%"));
        }
        wrapper.orderByDesc(Schedule::getStartTime);
        Page<Schedule> page = scheduleMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<ScheduleDTO> records = page.getRecords().stream().map(this::toDtoWithParticipants).toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    @Transactional(readOnly = true)
    public List<ScheduleDTO> calendar(ScheduleCalendarQuery query) {
        long userId = requireUserId();
        if (query == null || query.start() == null || query.end() == null
                || !query.end().isAfter(query.start())
                || Duration.between(query.start(), query.end()).compareTo(Duration.ofDays(MAX_CALENDAR_SPAN_DAYS)) > 0) {
            throw new BusinessException(OaErrorCode.SCHEDULE_TIME_INVALID);
        }
        LambdaQueryWrapper<Schedule> wrapper = new LambdaQueryWrapper<>();
        applyVisibility(wrapper, userId, currentOrgId(), query.scope());
        wrapper.eq(Schedule::getStatus, STATUS_ACTIVE);
        wrapper.lt(Schedule::getStartTime, query.end()).gt(Schedule::getEndTime, query.start());
        wrapper.orderByAsc(Schedule::getStartTime);
        return scheduleMapper.selectList(wrapper).stream().map(this::toDtoWithParticipants).toList();
    }

    @Transactional(readOnly = true)
    public ScheduleDTO get(Long id) {
        Schedule schedule = load(id);
        long userId = requireUserId();
        if (!canRead(schedule, userId, currentOrgId())) {
            throw new BusinessException(OaErrorCode.SCHEDULE_ACCESS_DENIED);
        }
        return toDtoWithParticipants(schedule);
    }

    @Transactional
    public ScheduleDTO save(ScheduleSaveCmd cmd) {
        if (cmd == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        long userId = requireUserId();
        Long orgId = currentOrgId();
        List<Long> participantIds = normalizeUserIds(cmd.participantIds());
        Instant now = Instant.now();
        Schedule schedule;
        if (cmd.id() == null) {
            validateScheduleFields(cmd);
            schedule = new Schedule();
            schedule.setId(idGenerator.nextId());
            schedule.setOwnerId(userId);
            schedule.setOrgId(orgId == null ? 0L : orgId);
            schedule.setSourceType("MANUAL");
            schedule.setStatus(STATUS_ACTIVE);
            schedule.setCreatedAt(now);
            schedule.setCreatedBy(userId);
            schedule.setVersion(0);
            schedule.setDeleted(false);
            applyEditableFields(schedule, cmd);
            schedule.setUpdatedAt(now);
            schedule.setUpdatedBy(userId);
            scheduleMapper.insert(schedule);
            replaceParticipants(schedule.getId(), participantIds, userId, now);
            auditSupport.record(userId, orgId, "SCHEDULE", schedule.getId(), AuditAction.CREATE,
                    "新建日程：" + schedule.getTitle(), null);
        } else {
            schedule = load(cmd.id());
            if (!userIdEquals(schedule.getOwnerId(), userId)) {
                throw new BusinessException(OaErrorCode.SCHEDULE_ACCESS_DENIED);
            }
            if (STATUS_CANCELLED.equals(schedule.getStatus())) {
                throw new BusinessException(OaErrorCode.SCHEDULE_STATUS_INVALID);
            }
            List<Long> existingIds = participantMapper.selectBySchedule(schedule.getId()).stream()
                    .map(ScheduleParticipant::getUserId).toList();
            if (SOURCE_MEETING.equals(schedule.getSourceType())) {
                assertMeetingSourceEditable(schedule, cmd, existingIds, participantIds);
                schedule.setLocation(cmd.location());
                schedule.setDescription(cmd.description());
            } else {
                validateScheduleFields(cmd);
                applyEditableFields(schedule, cmd);
                replaceParticipants(schedule.getId(), participantIds, userId, now);
            }
            schedule.setUpdatedAt(now);
            schedule.setUpdatedBy(userId);
            scheduleMapper.updateById(schedule);
            auditSupport.record(userId, orgId, "SCHEDULE", schedule.getId(), AuditAction.UPDATE,
                    "修改日程：" + schedule.getTitle(), null);
        }
        List<ScheduleConflictDTO> conflicts = findConflicts(schedule, participantIds);
        List<ScheduleParticipant> participants = participantMapper.selectBySchedule(schedule.getId());
        return toDto(schedule, participants, conflicts);
    }

    @Transactional
    public void delete(Long id) {
        Schedule schedule = load(id);
        long userId = requireUserId();
        if (!userIdEquals(schedule.getOwnerId(), userId)) {
            throw new BusinessException(OaErrorCode.SCHEDULE_ACCESS_DENIED);
        }
        scheduleMapper.cancelAndDelete(id, userId, Instant.now());
        auditSupport.record(userId, currentOrgId(), "SCHEDULE", id, AuditAction.DELETE,
                "删除日程：" + schedule.getTitle(), null);
    }

    @Transactional
    public void respond(ScheduleRespondCmd cmd) {
        if (cmd == null || cmd.scheduleId() == null || !hasText(cmd.response())
                || !RESPONSES.contains(cmd.response().trim().toUpperCase())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        long userId = requireUserId();
        Schedule schedule = load(cmd.scheduleId());
        if (STATUS_CANCELLED.equals(schedule.getStatus())) {
            throw new BusinessException(OaErrorCode.SCHEDULE_STATUS_INVALID);
        }
        ScheduleParticipant participant = participantMapper.selectOne(schedule.getId(), userId);
        if (participant == null) {
            throw new BusinessException(OaErrorCode.SCHEDULE_ACCESS_DENIED);
        }
        participant.setResponse(cmd.response().trim().toUpperCase());
        participant.setUpdatedAt(Instant.now());
        participant.setUpdatedBy(userId);
        participantMapper.updateById(participant);
    }

    public int remindDueSchedules() {
        Instant now = Instant.now();
        List<Schedule> candidates = scheduleMapper.selectReminderCandidates(
                now, now.plus(REMINDER_SCAN_WINDOW_MINUTES, ChronoUnit.MINUTES));
        int generated = 0;
        for (Schedule schedule : candidates) {
            int reminderMinutes = effectiveReminderMinutes(schedule);
            if (reminderMinutes <= 0) {
                continue;
            }
            Instant remindAt = schedule.getStartTime().minus(reminderMinutes, ChronoUnit.MINUTES);
            if (now.isBefore(remindAt)) {
                continue;
            }
            Set<Long> userIds = new LinkedHashSet<>();
            userIds.add(schedule.getOwnerId());
            participantMapper.selectBySchedule(schedule.getId())
                    .forEach(participant -> userIds.add(participant.getUserId()));
            String title = truncate("日程提醒：" + schedule.getTitle(), 256);
            for (Long userId : userIds) {
                todoService.create(userId, "SCHEDULE", schedule.getId() + ":" + userId, title,
                        schedule.getDescription(), "/oa/schedule?id=" + schedule.getId(),
                        "SCHEDULE", schedule.getId(), "NORMAL", schedule.getStartTime());
                generated++;
            }
        }
        return generated;
    }

    @Transactional(readOnly = true)
    public Schedule load(Long id) {
        if (id == null) {
            throw new BusinessException(OaErrorCode.SCHEDULE_NOT_FOUND);
        }
        Schedule schedule = scheduleMapper.selectById(id);
        if (schedule == null) {
            throw new BusinessException(OaErrorCode.SCHEDULE_NOT_FOUND);
        }
        return schedule;
    }

    public boolean canRead(Schedule schedule, long userId, Long orgId) {
        if (userIdEquals(schedule.getOwnerId(), userId)) {
            return true;
        }
        if (participantMapper.selectOne(schedule.getId(), userId) != null) {
            return true;
        }
        Long effectiveOrg = orgId == null ? 0L : orgId;
        return effectiveOrg.equals(schedule.getOrgId())
                && ("TEAM".equals(schedule.getVisibility()) || "ORG".equals(schedule.getVisibility()));
    }

    private int effectiveReminderMinutes(Schedule schedule) {
        if (schedule.getReminderMinutes() != null) {
            return schedule.getReminderMinutes();
        }
        return properties.getSchedule().getDefaultReminderMinutes();
    }

    private void validateScheduleFields(ScheduleSaveCmd cmd) {
        if (!hasText(cmd.title()) || cmd.title().length() > 256) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        if (cmd.startTime() == null || cmd.endTime() == null || !cmd.endTime().isAfter(cmd.startTime())
                || Duration.between(cmd.startTime(), cmd.endTime()).compareTo(Duration.ofDays(MAX_SPAN_DAYS)) > 0) {
            throw new BusinessException(OaErrorCode.SCHEDULE_TIME_INVALID);
        }
        String visibility = hasText(cmd.visibility()) ? cmd.visibility().trim().toUpperCase() : "PRIVATE";
        if (!VISIBILITIES.contains(visibility)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        if (cmd.reminderMinutes() != null
                && (cmd.reminderMinutes() < 0 || cmd.reminderMinutes() > MAX_REMINDER_MINUTES)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
    }

    private void applyEditableFields(Schedule schedule, ScheduleSaveCmd cmd) {
        schedule.setTitle(cmd.title().trim());
        schedule.setDescription(cmd.description());
        schedule.setStartTime(cmd.startTime());
        schedule.setEndTime(cmd.endTime());
        schedule.setAllDay(cmd.allDay());
        schedule.setLocation(cmd.location());
        schedule.setVisibility(hasText(cmd.visibility()) ? cmd.visibility().trim().toUpperCase() : "PRIVATE");
        schedule.setReminderMinutes(cmd.reminderMinutes());
    }

    private void assertMeetingSourceEditable(Schedule schedule, ScheduleSaveCmd cmd, List<Long> existingIds,
            List<Long> requestedIds) {
        boolean timeChanged = !Objects.equals(schedule.getStartTime(), cmd.startTime())
                || !Objects.equals(schedule.getEndTime(), cmd.endTime())
                || !Objects.equals(Boolean.TRUE.equals(schedule.getAllDay()), cmd.allDay());
        boolean coreChanged = timeChanged
                || !Objects.equals(schedule.getTitle(), cmd.title())
                || !Objects.equals(schedule.getVisibility(),
                        hasText(cmd.visibility()) ? cmd.visibility().trim().toUpperCase() : "PRIVATE")
                || !Objects.equals(schedule.getReminderMinutes(), cmd.reminderMinutes())
                || !new HashSet<>(existingIds).equals(new HashSet<>(requestedIds));
        if (coreChanged) {
            throw new BusinessException(OaErrorCode.SCHEDULE_SOURCE_LOCKED);
        }
    }

    private void replaceParticipants(Long scheduleId, List<Long> userIds, long operatorId, Instant now) {
        participantMapper.delete(new LambdaQueryWrapper<ScheduleParticipant>()
                .eq(ScheduleParticipant::getScheduleId, scheduleId));
        for (Long userId : userIds) {
            ScheduleParticipant participant = new ScheduleParticipant();
            participant.setId(idGenerator.nextId());
            participant.setScheduleId(scheduleId);
            participant.setUserId(userId);
            participant.setResponse("PENDING");
            participant.setCreatedAt(now);
            participant.setCreatedBy(operatorId);
            participant.setUpdatedAt(now);
            participant.setUpdatedBy(operatorId);
            participant.setVersion(0);
            participant.setDeleted(false);
            participantMapper.insert(participant);
        }
    }

    private List<ScheduleConflictDTO> findConflicts(Schedule schedule, List<Long> participantIds) {
        Set<Long> relatedUsers = new HashSet<>();
        relatedUsers.add(schedule.getOwnerId());
        relatedUsers.addAll(participantIds);
        List<Schedule> overlaps = scheduleMapper.selectOverlapping(
                schedule.getStartTime(), schedule.getEndTime(), schedule.getId());
        List<ScheduleConflictDTO> conflicts = new ArrayList<>();
        for (Schedule other : overlaps) {
            if (other.getOwnerId() != null && relatedUsers.contains(other.getOwnerId())) {
                conflicts.add(toConflict(other));
                continue;
            }
            List<ScheduleParticipant> participants = participantMapper.selectBySchedule(other.getId());
            if (participants.stream().anyMatch(p -> relatedUsers.contains(p.getUserId()))) {
                conflicts.add(toConflict(other));
            }
        }
        return conflicts;
    }

    private ScheduleConflictDTO toConflict(Schedule schedule) {
        return new ScheduleConflictDTO(schedule.getId(), schedule.getTitle(),
                schedule.getStartTime(), schedule.getEndTime());
    }

    private ScheduleDTO toDtoWithParticipants(Schedule schedule) {
        return toDto(schedule, participantMapper.selectBySchedule(schedule.getId()), List.of());
    }

    private ScheduleDTO toDto(Schedule schedule, List<ScheduleParticipant> participants,
            List<ScheduleConflictDTO> conflicts) {
        Set<Long> userIds = new HashSet<>();
        userIds.add(schedule.getOwnerId());
        participants.forEach(participant -> userIds.add(participant.getUserId()));
        Map<Long, String> names = loadNames(userIds);
        List<ScheduleParticipantDTO> participantDtos = participants.stream()
                .map(participant -> new ScheduleParticipantDTO(participant.getUserId(),
                        names.get(participant.getUserId()), participant.getResponse()))
                .toList();
        return new ScheduleDTO(schedule.getId(), schedule.getOwnerId(), names.get(schedule.getOwnerId()),
                schedule.getTitle(), schedule.getDescription(), schedule.getStartTime(), schedule.getEndTime(),
                Boolean.TRUE.equals(schedule.getAllDay()), schedule.getLocation(), schedule.getVisibility(),
                schedule.getSourceType(), schedule.getSourceId(), schedule.getReminderMinutes(),
                schedule.getStatus(), participantDtos, conflicts);
    }

    private Map<Long, String> loadNames(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        try {
            List<UserBriefDTO> users = userApi.batchGet(userIds);
            if (users == null) {
                return Map.of();
            }
            return users.stream()
                    .filter(user -> user.id() != null)
                    .collect(Collectors.toMap(UserBriefDTO::id, this::displayName, (first, second) -> first));
        } catch (RuntimeException ex) {
            return Map.of();
        }
    }

    private String displayName(UserBriefDTO user) {
        if (hasText(user.realName())) {
            return user.realName();
        }
        if (hasText(user.nickname())) {
            return user.nickname();
        }
        return user.username();
    }

    private void applyVisibility(LambdaQueryWrapper<Schedule> wrapper, long userId, Long orgId, String scope) {
        String effectiveScope = hasText(scope) ? scope.trim().toUpperCase() : "MY";
        Long effectiveOrg = orgId == null ? 0L : orgId;
        if ("TEAM".equals(effectiveScope) || "ORG".equals(effectiveScope)) {
            wrapper.and(q -> q.eq(Schedule::getOwnerId, userId)
                    .or().apply("EXISTS (SELECT 1 FROM eaio_oa.schedule_participant p"
                            + " WHERE p.schedule_id = eaio_oa.schedule.id AND p.deleted = FALSE"
                            + " AND p.user_id = {0})", userId)
                    .or(o -> o.eq(Schedule::getOrgId, effectiveOrg)
                            .in(Schedule::getVisibility, List.of("TEAM", "ORG"))));
        } else {
            wrapper.and(q -> q.eq(Schedule::getOwnerId, userId)
                    .or().apply("EXISTS (SELECT 1 FROM eaio_oa.schedule_participant p"
                            + " WHERE p.schedule_id = eaio_oa.schedule.id AND p.deleted = FALSE"
                            + " AND p.user_id = {0})", userId));
        }
    }

    private List<Long> normalizeUserIds(List<Long> userIds) {
        if (userIds == null) {
            return List.of();
        }
        return userIds.stream().filter(Objects::nonNull).distinct().toList();
    }

    private Long currentOrgId() {
        return tenantCtxProvider.current().map(TenantContext::orgId).orElse(null);
    }

    private long requireUserId() {
        return tenantCtxProvider.current().map(TenantContext::userId)
                .orElseThrow(() -> new BusinessException(OaErrorCode.SCHEDULE_ACCESS_DENIED));
    }

    private boolean userIdEquals(Long ownerId, long userId) {
        return ownerId != null && ownerId == userId;
    }

    private String escapeKeyword(String keyword) {
        if (!hasText(keyword)) {
            return null;
        }
        return TodoAggregator.escapeLike(keyword.trim());
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
