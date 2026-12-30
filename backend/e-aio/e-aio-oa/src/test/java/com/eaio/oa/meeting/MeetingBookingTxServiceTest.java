package com.eaio.oa.meeting;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.MeetingBookCmd;
import com.eaio.oa.schedule.Schedule;
import com.eaio.oa.schedule.ScheduleMapper;
import com.eaio.oa.schedule.ScheduleParticipant;
import com.eaio.oa.schedule.ScheduleParticipantMapper;
import com.eaio.oa.todo.TodoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MeetingBookingTxServiceTest {

    private MeetingBookingMapper bookingMapper;
    private MeetingRoomMapper roomMapper;
    private ScheduleMapper scheduleMapper;
    private ScheduleParticipantMapper participantMapper;
    private TodoService todoService;
    private MeetingBookingTxService service;

    @BeforeEach
    void setUp() {
        bookingMapper = mock(MeetingBookingMapper.class);
        roomMapper = mock(MeetingRoomMapper.class);
        scheduleMapper = mock(ScheduleMapper.class);
        participantMapper = mock(ScheduleParticipantMapper.class);
        todoService = mock(TodoService.class);
        IdGenerator idGenerator = mock(IdGenerator.class);
        when(idGenerator.nextId()).thenReturn(5001L, 6001L, 7001L, 7002L);
        service = new MeetingBookingTxService(bookingMapper, roomMapper, scheduleMapper, participantMapper,
                todoService, new MeetingJsonSupport(new com.fasterxml.jackson.databind.ObjectMapper()),
                idGenerator);
    }

    @Test
    void roomConflictRejectsAndWritesNothing() {
        when(bookingMapper.selectRoomConflict(anyLong(), any(), any()))
                .thenReturn(new MeetingBooking());
        assertThatThrownBy(() -> service.createBooking(cmd(), room(), 100L, 1L, List.of(200L)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.ROOM_BOOKING_CONFLICT.getCode());
        verify(bookingMapper, never()).insert(any(MeetingBooking.class));
        verify(scheduleMapper, never()).insert(any(Schedule.class));
    }

    @Test
    void organizerConflictRejects() {
        when(bookingMapper.selectRoomConflict(anyLong(), any(), any())).thenReturn(null);
        when(bookingMapper.selectOrganizerConflict(anyLong(), any(), any()))
                .thenReturn(new MeetingBooking());
        assertThatThrownBy(() -> service.createBooking(cmd(), room(), 100L, 1L, List.of(200L)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.ROOM_BOOKING_CONFLICT.getCode());
    }

    @Test
    void successWritesBookingScheduleParticipantsAndMeetingTodo() {
        when(bookingMapper.selectRoomConflict(anyLong(), any(), any())).thenReturn(null);
        when(bookingMapper.selectOrganizerConflict(anyLong(), any(), any())).thenReturn(null);

        MeetingBooking booking = service.createBooking(cmd(), room(), 100L, 1L, List.of(200L));

        verify(bookingMapper).insert(any(MeetingBooking.class));
        verify(scheduleMapper).insert(any(Schedule.class));
        verify(participantMapper, org.mockito.Mockito.times(2)).insert(any(ScheduleParticipant.class));
        verify(todoService).create(org.mockito.ArgumentMatchers.eq(200L), org.mockito.ArgumentMatchers.eq("MEETING"),
                org.mockito.ArgumentMatchers.eq("5001:200"), any(), any(), any(), any(), any(), any(), any());
        org.assertj.core.api.Assertions.assertThat(booking.getStatus()).isEqualTo("BOOKED");
    }

    private static MeetingBookCmd cmd() {
        return new MeetingBookCmd(1L, "周会", Instant.parse("2026-12-30T10:00:00Z"),
                Instant.parse("2026-12-30T11:00:00Z"), List.of(200L), "备注");
    }

    private static MeetingRoom room() {
        MeetingRoom room = new MeetingRoom();
        room.setId(1L);
        room.setName("一号会议室");
        room.setOrgId(1L);
        return room;
    }
}
