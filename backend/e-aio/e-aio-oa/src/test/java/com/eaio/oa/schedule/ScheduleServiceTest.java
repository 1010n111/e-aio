package com.eaio.oa.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.ScheduleCalendarQuery;
import com.eaio.oa.api.dto.ScheduleSaveCmd;
import com.eaio.oa.api.dto.ScheduleRespondCmd;
import com.eaio.oa.support.OaAuditSupport;
import com.eaio.oa.support.OaProperties;
import com.eaio.oa.todo.TodoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ScheduleServiceTest {

    private ScheduleMapper scheduleMapper;
    private ScheduleParticipantMapper participantMapper;
    private UserApi userApi;
    private TenantCtxProvider tenantCtxProvider;
    private IdGenerator idGenerator;
    private TodoService todoService;
    private ScheduleService service;

    @BeforeEach
    void setUp() {
        scheduleMapper = mock(ScheduleMapper.class);
        participantMapper = mock(ScheduleParticipantMapper.class);
        userApi = mock(UserApi.class);
        tenantCtxProvider = mock(TenantCtxProvider.class);
        idGenerator = mock(IdGenerator.class);
        todoService = mock(TodoService.class);
        OaAuditSupport auditSupport = mock(OaAuditSupport.class);
        service = new ScheduleService(scheduleMapper, participantMapper, userApi, tenantCtxProvider,
                idGenerator, new OaProperties(), todoService, auditSupport);
        when(tenantCtxProvider.current()).thenReturn(Optional.of(
                new TenantContext(100L, "u100", 1L, "/1", false, "s", 0)));
        when(idGenerator.nextId()).thenReturn(9001L);
        when(userApi.batchGet(anyCollection())).thenAnswer(invocation -> {
            Iterable<Long> ids = invocation.getArgument(0);
            return java.util.stream.StreamSupport.stream(ids.spliterator(), false)
                    .map(id -> new UserBriefDTO(id, "u" + id, "昵称" + id, "姓名" + id, null))
                    .toList();
        });
    }

    @Test
    void createRejectsInvalidTimeRange() {
        ScheduleSaveCmd cmd = saveCmd(null, Instant.parse("2026-12-30T10:00:00Z"),
                Instant.parse("2026-12-30T09:00:00Z"), List.of());
        assertThatThrownBy(() -> service.save(cmd))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.SCHEDULE_TIME_INVALID.getCode());
    }

    @Test
    void createRejectsSpanOverThirtyOneDays() {
        ScheduleSaveCmd cmd = saveCmd(null, Instant.parse("2026-12-30T10:00:00Z"),
                Instant.parse("2027-02-10T10:00:00Z"), List.of());
        assertThatThrownBy(() -> service.save(cmd))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.SCHEDULE_TIME_INVALID.getCode());
    }

    @Test
    void createInsertsScheduleAndParticipantsAndReturnsConflicts() {
        when(scheduleMapper.selectOverlapping(any(), any(), any())).thenReturn(List.of());
        ScheduleSaveCmd cmd = saveCmd(null, Instant.parse("2026-12-30T10:00:00Z"),
                Instant.parse("2026-12-30T11:00:00Z"), List.of(200L));

        var dto = service.save(cmd);

        assertThat(dto.id()).isEqualTo(9001L);
        assertThat(dto.ownerId()).isEqualTo(100L);
        assertThat(dto.status()).isEqualTo("ACTIVE");
        verify(scheduleMapper).insert(any(Schedule.class));
        verify(participantMapper).insert(any(ScheduleParticipant.class));
    }

    @Test
    void saveReturnsOverlappingConflictsWithoutRejecting() {
        Schedule other = schedule(9002L, 100L, "冲突日程", "ACTIVE");
        when(scheduleMapper.selectOverlapping(any(), any(), any())).thenReturn(List.of(other));
        when(participantMapper.selectBySchedule(9002L)).thenReturn(List.of());
        ScheduleSaveCmd cmd = saveCmd(null, Instant.parse("2026-12-30T10:00:00Z"),
                Instant.parse("2026-12-30T11:00:00Z"), List.of());

        var dto = service.save(cmd);

        assertThat(dto.conflicts()).hasSize(1);
        assertThat(dto.conflicts().get(0).scheduleId()).isEqualTo(9002L);
    }

    @Test
    void nonOwnerCannotUpdate() {
        Schedule existing = schedule(9001L, 200L, "他人日程", "ACTIVE");
        when(scheduleMapper.selectById(9001L)).thenReturn(existing);
        ScheduleSaveCmd cmd = saveCmd(9001L, Instant.parse("2026-12-30T10:00:00Z"),
                Instant.parse("2026-12-30T11:00:00Z"), List.of());

        assertThatThrownBy(() -> service.save(cmd))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.SCHEDULE_ACCESS_DENIED.getCode());
        verify(scheduleMapper, never()).updateById(any(Schedule.class));
    }

    @Test
    void cancelledScheduleCannotUpdate() {
        Schedule existing = schedule(9001L, 100L, "已取消", "CANCELLED");
        when(scheduleMapper.selectById(9001L)).thenReturn(existing);
        ScheduleSaveCmd cmd = saveCmd(9001L, Instant.parse("2026-12-30T10:00:00Z"),
                Instant.parse("2026-12-30T11:00:00Z"), List.of());

        assertThatThrownBy(() -> service.save(cmd))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.SCHEDULE_STATUS_INVALID.getCode());
    }

    @Test
    void meetingSourceScheduleLocksTimeButAllowsLocation() {
        Schedule existing = schedule(9001L, 100L, "会议日程", "ACTIVE");
        existing.setSourceType("MEETING");
        existing.setSourceId(5001L);
        existing.setVisibility("TEAM");
        existing.setStartTime(Instant.parse("2026-12-30T10:00:00Z"));
        existing.setEndTime(Instant.parse("2026-12-30T11:00:00Z"));
        ScheduleParticipant attendee = participant(9001L, 200L, "PENDING");
        when(scheduleMapper.selectById(9001L)).thenReturn(existing);
        when(participantMapper.selectBySchedule(9001L)).thenReturn(List.of(attendee));

        ScheduleSaveCmd changedTime = saveCmd(9001L, Instant.parse("2026-12-30T12:00:00Z"),
                Instant.parse("2026-12-30T13:00:00Z"), List.of(200L));
        assertThatThrownBy(() -> service.save(changedTime))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.SCHEDULE_SOURCE_LOCKED.getCode());

        ScheduleSaveCmd locationOnly = new ScheduleSaveCmd(9001L, "会议日程", "备注",
                Instant.parse("2026-12-30T10:00:00Z"), Instant.parse("2026-12-30T11:00:00Z"),
                false, "301 会议室", "TEAM", 15, List.of(200L));
        var dto = service.save(locationOnly);
        assertThat(dto.location()).isEqualTo("301 会议室");
        verify(participantMapper, never()).delete(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
        verify(scheduleMapper).updateById(any(Schedule.class));
    }

    @Test
    void respondRejectsNonParticipantAndUpserts() {
        Schedule existing = schedule(9001L, 100L, "日程", "ACTIVE");
        when(scheduleMapper.selectById(9001L)).thenReturn(existing);
        when(participantMapper.selectOne(9001L, 100L)).thenReturn(null);

        assertThatThrownBy(() -> service.respond(new ScheduleRespondCmd(9001L, "ACCEPTED")))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.SCHEDULE_ACCESS_DENIED.getCode());

        ScheduleParticipant participant = participant(9001L, 100L, "PENDING");
        when(participantMapper.selectOne(9001L, 100L)).thenReturn(participant);
        service.respond(new ScheduleRespondCmd(9001L, "accepted"));
        assertThat(participant.getResponse()).isEqualTo("ACCEPTED");
        verify(participantMapper).updateById(participant);
    }

    @Test
    void getVisibilityRules() {
        Schedule own = schedule(9001L, 100L, "我的", "ACTIVE");
        when(scheduleMapper.selectById(9001L)).thenReturn(own);
        assertThat(service.get(9001L).id()).isEqualTo(9001L);

        Schedule privateOther = schedule(9002L, 200L, "他人私密", "ACTIVE");
        privateOther.setVisibility("PRIVATE");
        privateOther.setOrgId(1L);
        when(scheduleMapper.selectById(9002L)).thenReturn(privateOther);
        when(participantMapper.selectOne(9002L, 100L)).thenReturn(null);
        assertThatThrownBy(() -> service.get(9002L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.SCHEDULE_ACCESS_DENIED.getCode());

        Schedule team = schedule(9003L, 200L, "团队", "ACTIVE");
        team.setVisibility("TEAM");
        team.setOrgId(1L);
        when(scheduleMapper.selectById(9003L)).thenReturn(team);
        assertThat(service.get(9003L).id()).isEqualTo(9003L);
    }

    @Test
    void calendarRejectsSpanOver366Days() {
        ScheduleCalendarQuery query = new ScheduleCalendarQuery(
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2027-02-01T00:00:00Z"), "MY", null);
        assertThatThrownBy(() -> service.calendar(query))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.SCHEDULE_TIME_INVALID.getCode());
    }

    @Test
    void deleteOnlyOwnerAndCancels() {
        Schedule own = schedule(9001L, 100L, "日程", "ACTIVE");
        when(scheduleMapper.selectById(9001L)).thenReturn(own);
        service.delete(9001L);
        verify(scheduleMapper).cancelAndDelete(eq(9001L), eq(100L), any(Instant.class));

        Schedule other = schedule(9002L, 200L, "他人", "ACTIVE");
        when(scheduleMapper.selectById(9002L)).thenReturn(other);
        assertThatThrownBy(() -> service.delete(9002L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.SCHEDULE_ACCESS_DENIED.getCode());
    }

    @Test
    void reminderGeneratesForOwnerAndParticipantsAndSkipsZeroAndOutOfWindow() {
        Instant now = Instant.now();
        Schedule due = schedule(1L, 100L, "即将开始", "ACTIVE");
        due.setStartTime(now.plus(10, ChronoUnit.MINUTES));
        due.setReminderMinutes(null);
        Schedule zero = schedule(2L, 100L, "不提醒", "ACTIVE");
        zero.setStartTime(now.plus(10, ChronoUnit.MINUTES));
        zero.setReminderMinutes(0);
        Schedule later = schedule(3L, 100L, "窗口外", "ACTIVE");
        later.setStartTime(now.plus(60, ChronoUnit.MINUTES));
        later.setReminderMinutes(15);
        when(scheduleMapper.selectReminderCandidates(any(), any())).thenReturn(List.of(due, zero, later));
        when(participantMapper.selectBySchedule(1L))
                .thenReturn(List.of(participant(1L, 200L, "PENDING")));

        int generated = service.remindDueSchedules();
        assertThat(generated).isEqualTo(2);
        verify(todoService).create(eq(100L), eq("SCHEDULE"), eq("1:100"), any(), any(), any(),
                any(), any(), any(), any());
        verify(todoService).create(eq(200L), eq("SCHEDULE"), eq("1:200"), any(), any(), any(),
                any(), any(), any(), any());
        verify(todoService, never()).create(anyLong(), eq("SCHEDULE"), eq("2:100"), any(), any(), any(),
                any(), any(), any(), any());
        verify(todoService, never()).create(anyLong(), eq("SCHEDULE"), eq("3:100"), any(), any(), any(),
                any(), any(), any(), any());

        service.remindDueSchedules();
        verify(todoService, times(4)).create(anyLong(), eq("SCHEDULE"), any(), any(), any(), any(),
                any(), any(), any(), any());
    }

    private static ScheduleSaveCmd saveCmd(Long id, Instant start, Instant end, List<Long> participants) {
        return new ScheduleSaveCmd(id, "测试日程", "描述", start, end, false, "会议室",
                "PRIVATE", 15, participants);
    }

    private static Schedule schedule(Long id, Long ownerId, String title, String status) {
        Schedule schedule = new Schedule();
        schedule.setId(id);
        schedule.setOwnerId(ownerId);
        schedule.setOrgId(1L);
        schedule.setTitle(title);
        schedule.setStartTime(Instant.parse("2026-12-30T10:00:00Z"));
        schedule.setEndTime(Instant.parse("2026-12-30T11:00:00Z"));
        schedule.setAllDay(false);
        schedule.setVisibility("PRIVATE");
        schedule.setSourceType("MANUAL");
        schedule.setReminderMinutes(15);
        schedule.setStatus(status);
        return schedule;
    }

    private static ScheduleParticipant participant(Long scheduleId, Long userId, String response) {
        ScheduleParticipant participant = new ScheduleParticipant();
        participant.setId(scheduleId * 10 + userId);
        participant.setScheduleId(scheduleId);
        participant.setUserId(userId);
        participant.setResponse(response);
        return participant;
    }
}
