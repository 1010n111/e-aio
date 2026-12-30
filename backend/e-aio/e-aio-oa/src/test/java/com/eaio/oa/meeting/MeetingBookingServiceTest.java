package com.eaio.oa.meeting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.MeetingBookCmd;
import com.eaio.oa.api.dto.MeetingTimelineQuery;
import com.eaio.oa.support.OaAuditSupport;
import com.eaio.oa.support.OaRedisLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;

class MeetingBookingServiceTest {

    private MeetingBookingMapper bookingMapper;
    private MeetingRoomMapper roomMapper;
    private MeetingMinutesMapper minutesMapper;
    private MeetingBookingTxService txService;
    private OaRedisLock redisLock;
    private UserApi userApi;
    private TenantCtxProvider tenantCtxProvider;
    private MeetingService service;
    private MeetingJsonSupport jsonSupport;

    @BeforeEach
    void setUp() {
        bookingMapper = mock(MeetingBookingMapper.class);
        roomMapper = mock(MeetingRoomMapper.class);
        minutesMapper = mock(MeetingMinutesMapper.class);
        txService = mock(MeetingBookingTxService.class);
        redisLock = mock(OaRedisLock.class);
        userApi = mock(UserApi.class);
        tenantCtxProvider = mock(TenantCtxProvider.class);
        jsonSupport = new MeetingJsonSupport(new com.fasterxml.jackson.databind.ObjectMapper());
        service = new MeetingService(bookingMapper, roomMapper, minutesMapper, txService, redisLock,
                userApi, tenantCtxProvider, jsonSupport, mock(OaAuditSupport.class));
        SecurityContextHolder.clearContext();
        when(tenantCtxProvider.current()).thenReturn(Optional.of(
                new TenantContext(100L, "u100", 1L, "/1", false, "s", 0)));
        when(userApi.batchGet(anyCollection())).thenAnswer(invocation -> {
            Iterable<Long> ids = invocation.getArgument(0);
            return java.util.stream.StreamSupport.stream(ids.spliterator(), false)
                    .map(id -> new UserBriefDTO(id, "u" + id, "昵称" + id, "姓名" + id, null))
                    .toList();
        });
    }

    @Test
    void bookRejectsInvalidTime() {
        MeetingRoom room = room(1L, "ENABLED");
        when(roomMapper.selectById(1L)).thenReturn(room);
        MeetingBookCmd bad = cmd(Instant.parse("2026-12-30T10:00:00Z"),
                Instant.parse("2026-12-30T09:00:00Z"), List.of());
        assertThatThrownBy(() -> service.book(bad))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.BOOKING_TIME_INVALID.getCode());

        MeetingBookCmd tooLong = cmd(Instant.parse("2026-12-30T10:00:00Z"),
                Instant.parse("2026-12-31T12:00:00Z"), List.of());
        assertThatThrownBy(() -> service.book(tooLong))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.BOOKING_TIME_INVALID.getCode());
        verify(redisLock, never()).tryLock(any(), any(), any(String[].class));
    }

    @Test
    void bookRejectsMissingOrDisabledRoom() {
        when(roomMapper.selectById(1L)).thenReturn(null);
        assertThatThrownBy(() -> service.book(cmd(Instant.parse("2026-12-30T10:00:00Z"),
                Instant.parse("2026-12-30T11:00:00Z"), List.of())))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.ROOM_NOT_FOUND.getCode());

        when(roomMapper.selectById(1L)).thenReturn(room(1L, "DISABLED"));
        assertThatThrownBy(() -> service.book(cmd(Instant.parse("2026-12-30T10:00:00Z"),
                Instant.parse("2026-12-30T11:00:00Z"), List.of())))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.ROOM_DISABLED.getCode());
    }

    @Test
    void bookRejectsUnknownAttendee() {
        when(roomMapper.selectById(1L)).thenReturn(room(1L, "ENABLED"));
        when(userApi.batchGet(anyCollection())).thenReturn(List.of(
                new UserBriefDTO(200L, "u200", "n", "n", null)));
        MeetingBookCmd cmd = cmd(Instant.parse("2026-12-30T10:00:00Z"),
                Instant.parse("2026-12-30T11:00:00Z"), List.of(200L, 201L));

        assertThatThrownBy(() -> service.book(cmd))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.BOOKING_ATTENDEE_INVALID.getCode());
    }

    @Test
    void bookFailsWhenLockUnavailable() {
        when(roomMapper.selectById(1L)).thenReturn(room(1L, "ENABLED"));
        when(redisLock.tryLock(any(Duration.class), any(Duration.class), any(String[].class)))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.book(cmd(Instant.parse("2026-12-30T10:00:00Z"),
                Instant.parse("2026-12-30T11:00:00Z"), List.of(200L))))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.ROOM_BOOKING_CONFLICT.getCode());
        verify(txService, never()).createBooking(any(), any(), anyLong(), any(), any());
    }

    @Test
    void bookSuccessDelegatesToTxAndReturnsDto() {
        when(roomMapper.selectById(1L)).thenReturn(room(1L, "ENABLED"));
        OaRedisLock.LockHandle handle = mock(OaRedisLock.LockHandle.class);
        when(redisLock.tryLock(any(Duration.class), any(Duration.class), any(String[].class)))
                .thenReturn(Optional.of(handle));
        MeetingBooking booking = booking(5001L, 1L, 100L, "[200]", "BOOKED");
        when(txService.createBooking(any(), any(), anyLong(), any(), any())).thenReturn(booking);
        when(minutesMapper.selectByBooking(5001L)).thenReturn(null);

        var dto = service.book(cmd(Instant.parse("2026-12-30T10:00:00Z"),
                Instant.parse("2026-12-30T11:00:00Z"), List.of(200L)));

        assertThat(dto.id()).isEqualTo(5001L);
        assertThat(dto.attendeeIds()).containsExactly(200L);
        verify(handle).close();
    }

    @Test
    void cancelRulesAndDelegates() {
        MeetingBooking booking = booking(5001L, 1L, 100L, "[]", "BOOKED");
        when(bookingMapper.selectById(5001L)).thenReturn(booking);
        service.cancel(5001L);
        verify(txService).cancelBooking(booking, 100L);

        booking.setStatus("CANCELLED");
        assertThatThrownBy(() -> service.cancel(5001L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.BOOKING_STATUS_INVALID.getCode());
    }

    @Test
    void nonOrganizerWithoutAuthorityCannotCancel() {
        when(tenantCtxProvider.current()).thenReturn(Optional.of(
                new TenantContext(200L, "u200", 1L, "/1", false, "s", 0)));
        MeetingBooking booking = booking(5001L, 1L, 100L, "[]", "BOOKED");
        when(bookingMapper.selectById(5001L)).thenReturn(booking);

        assertThatThrownBy(() -> service.cancel(5001L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.BOOKING_NOT_FOUND.getCode());
    }

    @Test
    void timelineBuildsFreeAndBookedSlots() {
        when(roomMapper.selectById(1L)).thenReturn(room(1L, "ENABLED"));
        MeetingBooking booked = booking(5001L, 1L, 100L, "[]", "BOOKED");
        booked.setStartTime(Instant.parse("2026-12-30T10:00:00Z"));
        booked.setEndTime(Instant.parse("2026-12-30T11:00:00Z"));
        when(bookingMapper.selectTimeline(eq(1L), any(), any())).thenReturn(List.of(booked));

        var timeline = service.timeline(new MeetingTimelineQuery(1L, LocalDate.of(2026, 12, 30)));

        assertThat(timeline.slots()).hasSize(3);
        assertThat(timeline.slots().get(0).booked()).isFalse();
        assertThat(timeline.slots().get(0).startTime()).isEqualTo(
                LocalDate.of(2026, 12, 30).atStartOfDay(ZoneOffset.UTC).toInstant());
        assertThat(timeline.slots().get(1).booked()).isTrue();
        assertThat(timeline.slots().get(1).bookingId()).isEqualTo(5001L);
        assertThat(timeline.slots().get(2).booked()).isFalse();
    }

    private static MeetingRoom room(Long id, String status) {
        MeetingRoom room = new MeetingRoom();
        room.setId(id);
        room.setCode("R1");
        room.setName("一号会议室");
        room.setOrgId(1L);
        room.setStatus(status);
        return room;
    }

    private static MeetingBooking booking(Long id, Long roomId, Long organizerId, String attendees,
            String status) {
        MeetingBooking booking = new MeetingBooking();
        booking.setId(id);
        booking.setRoomId(roomId);
        booking.setOrganizerId(organizerId);
        booking.setAttendeeIds(attendees);
        booking.setStatus(status);
        booking.setTitle("周会");
        booking.setStartTime(Instant.parse("2026-12-30T10:00:00Z"));
        booking.setEndTime(Instant.parse("2026-12-30T11:00:00Z"));
        return booking;
    }

    private static MeetingBookCmd cmd(Instant start, Instant end, List<Long> attendees) {
        return new MeetingBookCmd(1L, "周会", start, end, attendees, "备注");
    }
}
