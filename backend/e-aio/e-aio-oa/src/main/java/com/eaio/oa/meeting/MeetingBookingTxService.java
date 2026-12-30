package com.eaio.oa.meeting;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.MeetingBookCmd;
import com.eaio.oa.schedule.Schedule;
import com.eaio.oa.schedule.ScheduleMapper;
import com.eaio.oa.schedule.ScheduleParticipant;
import com.eaio.oa.schedule.ScheduleParticipantMapper;
import com.eaio.oa.todo.TodoService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class MeetingBookingTxService {

    private static final String BOOKED = "BOOKED";
    private static final String CANCELLED = "CANCELLED";
    private static final String SCHEDULE_ACTIVE = "ACTIVE";
    private static final String MEETING_SOURCE = "MEETING";

    private final MeetingBookingMapper bookingMapper;
    private final MeetingRoomMapper roomMapper;
    private final ScheduleMapper scheduleMapper;
    private final ScheduleParticipantMapper participantMapper;
    private final TodoService todoService;
    private final MeetingJsonSupport jsonSupport;
    private final IdGenerator idGenerator;

    public MeetingBookingTxService(MeetingBookingMapper bookingMapper, MeetingRoomMapper roomMapper,
            ScheduleMapper scheduleMapper, ScheduleParticipantMapper participantMapper, TodoService todoService,
            MeetingJsonSupport jsonSupport, IdGenerator idGenerator) {
        this.bookingMapper = bookingMapper;
        this.roomMapper = roomMapper;
        this.scheduleMapper = scheduleMapper;
        this.participantMapper = participantMapper;
        this.todoService = todoService;
        this.jsonSupport = jsonSupport;
        this.idGenerator = idGenerator;
    }

    @Transactional
    public MeetingBooking createBooking(MeetingBookCmd cmd, MeetingRoom room, long organizerId, Long orgId,
            List<Long> attendees) {
        Instant now = Instant.now();
        roomMapper.selectForUpdate(room.getId());
        if (bookingMapper.selectRoomConflict(room.getId(), cmd.startTime(), cmd.endTime()) != null) {
            throw new BusinessException(OaErrorCode.ROOM_BOOKING_CONFLICT);
        }
        if (bookingMapper.selectOrganizerConflict(organizerId, cmd.startTime(), cmd.endTime()) != null) {
            throw new BusinessException(OaErrorCode.ROOM_BOOKING_CONFLICT);
        }

        MeetingBooking booking = new MeetingBooking();
        booking.setId(idGenerator.nextId());
        booking.setRoomId(room.getId());
        booking.setTitle(cmd.title().trim());
        booking.setOrganizerId(organizerId);
        booking.setStartTime(cmd.startTime());
        booking.setEndTime(cmd.endTime());
        booking.setAttendeeIds(jsonSupport.writeIds(attendees));
        booking.setRemark(cmd.remark());
        booking.setStatus(BOOKED);
        booking.setCreatedAt(now);
        booking.setCreatedBy(organizerId);
        booking.setUpdatedAt(now);
        booking.setUpdatedBy(organizerId);
        booking.setVersion(0);
        booking.setDeleted(false);
        bookingMapper.insert(booking);

        Schedule schedule = new Schedule();
        schedule.setId(idGenerator.nextId());
        schedule.setOwnerId(organizerId);
        schedule.setOrgId(orgId == null ? 0L : orgId);
        schedule.setTitle(booking.getTitle());
        schedule.setDescription(booking.getRemark());
        schedule.setStartTime(booking.getStartTime());
        schedule.setEndTime(booking.getEndTime());
        schedule.setAllDay(false);
        schedule.setLocation(room.getName());
        schedule.setVisibility("TEAM");
        schedule.setSourceType(MEETING_SOURCE);
        schedule.setSourceId(booking.getId());
        schedule.setReminderMinutes(null);
        schedule.setStatus(SCHEDULE_ACTIVE);
        schedule.setCreatedAt(now);
        schedule.setCreatedBy(organizerId);
        schedule.setUpdatedAt(now);
        schedule.setUpdatedBy(organizerId);
        schedule.setVersion(0);
        schedule.setDeleted(false);
        scheduleMapper.insert(schedule);

        Set<Long> participantUserIds = new LinkedHashSet<>();
        participantUserIds.add(organizerId);
        participantUserIds.addAll(attendees);
        for (Long userId : participantUserIds) {
            ScheduleParticipant participant = new ScheduleParticipant();
            participant.setId(idGenerator.nextId());
            participant.setScheduleId(schedule.getId());
            participant.setUserId(userId);
            participant.setResponse(userId == organizerId ? "ACCEPTED" : "PENDING");
            participant.setCreatedAt(now);
            participant.setCreatedBy(organizerId);
            participant.setUpdatedAt(now);
            participant.setUpdatedBy(organizerId);
            participant.setVersion(0);
            participant.setDeleted(false);
            participantMapper.insert(participant);
        }

        for (Long userId : attendees) {
            todoService.create(userId, "MEETING", booking.getId() + ":" + userId,
                    truncate("会议邀请：" + booking.getTitle(), 256), booking.getRemark(),
                    "/oa/meeting?id=" + booking.getId(), "MEETING", booking.getId(), "NORMAL",
                    booking.getStartTime());
        }
        return booking;
    }

    @Transactional
    public void cancelBooking(MeetingBooking booking, long operatorId) {
        Instant now = Instant.now();
        booking.setStatus(CANCELLED);
        booking.setUpdatedAt(now);
        booking.setUpdatedBy(operatorId);
        bookingMapper.updateById(booking);

        Schedule schedule = scheduleMapper.selectOne(new LambdaQueryWrapper<Schedule>()
                .eq(Schedule::getSourceType, MEETING_SOURCE)
                .eq(Schedule::getSourceId, booking.getId()));
        if (schedule != null && SCHEDULE_ACTIVE.equals(schedule.getStatus())) {
            schedule.setStatus(CANCELLED);
            schedule.setUpdatedAt(now);
            schedule.setUpdatedBy(operatorId);
            scheduleMapper.updateById(schedule);
        }

        List<Long> attendeeIds = jsonSupport.readIds(booking.getAttendeeIds());
        for (Long userId : attendeeIds) {
            cancelTodoIfPending(userId, "MEETING", booking.getId() + ":" + userId);
        }
        if (schedule != null) {
            Set<Long> scheduleUsers = new LinkedHashSet<>();
            scheduleUsers.add(booking.getOrganizerId());
            scheduleUsers.addAll(attendeeIds);
            for (Long userId : scheduleUsers) {
                cancelTodoIfPending(userId, "SCHEDULE", schedule.getId() + ":" + userId);
            }
        }
    }

    private void cancelTodoIfPending(long userId, String sourceType, String sourceId) {
        var todo = todoService.findByUserAndSource(userId, sourceType, sourceId);
        if (todo != null && TodoService.STATUS_PENDING.equals(todo.getStatus())) {
            todoService.cancelForUser(userId, sourceType, sourceId);
        }
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
