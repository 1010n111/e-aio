package com.eaio.oa.meeting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.ActionItemDTO;
import com.eaio.oa.api.dto.MinutesPublishCmd;
import com.eaio.oa.api.dto.MinutesSaveCmd;
import com.eaio.oa.support.OaAuditSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;

class MinutesServiceTest {

    private MeetingMinutesMapper minutesMapper;
    private MeetingBookingMapper bookingMapper;
    private UserApi userApi;
    private TenantCtxProvider tenantCtxProvider;
    private MinutesService service;
    private final AtomicLong currentUser = new AtomicLong(100L);

    @BeforeEach
    void setUp() {
        minutesMapper = mock(MeetingMinutesMapper.class);
        bookingMapper = mock(MeetingBookingMapper.class);
        userApi = mock(UserApi.class);
        tenantCtxProvider = mock(TenantCtxProvider.class);
        IdGenerator idGenerator = mock(IdGenerator.class);
        when(idGenerator.nextId()).thenReturn(8001L);
        service = new MinutesService(minutesMapper, bookingMapper,
                new MeetingJsonSupport(new com.fasterxml.jackson.databind.ObjectMapper()), userApi,
                tenantCtxProvider, idGenerator, mock(OaAuditSupport.class));
        SecurityContextHolder.clearContext();
        when(tenantCtxProvider.current()).thenAnswer(invocation -> Optional.of(new TenantContext(
                currentUser.get(), "u" + currentUser.get(), 1L, "/1", false, "s", 0)));
        when(userApi.batchGet(anyCollection())).thenAnswer(invocation -> {
            Iterable<Long> ids = invocation.getArgument(0);
            return java.util.stream.StreamSupport.stream(ids.spliterator(), false)
                    .map(id -> new UserBriefDTO(id, "u" + id, "n" + id, "n" + id, null))
                    .toList();
        });
        when(bookingMapper.selectById(5001L)).thenReturn(booking("BOOKED"));
    }

    @Test
    void getRejectsOutsiderAndMissingMinutes() {
        currentUser.set(300L);
        assertThatThrownBy(() -> service.get(5001L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.BOOKING_NOT_FOUND.getCode());

        currentUser.set(200L);
        when(minutesMapper.selectByBooking(5001L)).thenReturn(null);
        assertThatThrownBy(() -> service.get(5001L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.MINUTES_NOT_FOUND.getCode());
    }

    @Test
    void draftVisibleOnlyToAuthorAndOrganizer() {
        MeetingMinutes draft = minutes(8001L, "DRAFT", 300L);
        when(minutesMapper.selectByBooking(5001L)).thenReturn(draft);

        currentUser.set(200L);
        assertThatThrownBy(() -> service.get(5001L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.MINUTES_NOT_FOUND.getCode());

        currentUser.set(300L);
        assertThat(service.get(5001L).status()).isEqualTo("DRAFT");

        currentUser.set(100L);
        assertThat(service.get(5001L).status()).isEqualTo("DRAFT");
    }

    @Test
    void publishedVisibleToParticipant() {
        MeetingMinutes published = minutes(8001L, "PUBLISHED", 300L);
        published.setPublishedAt(Instant.now());
        when(minutesMapper.selectByBooking(5001L)).thenReturn(published);

        currentUser.set(200L);
        var dto = service.get(5001L);
        assertThat(dto.status()).isEqualTo("PUBLISHED");
        assertThat(dto.publishedAt()).isNotNull();
    }

    @Test
    void saveUpsertsDraftAndBlocksPublished() {
        MinutesSaveCmd cmd = new MinutesSaveCmd(5001L, "讨论内容",
                List.of(new ActionItemDTO("跟进方案", 200L, "2027-01-05")));

        var created = service.save(cmd);
        assertThat(created.id()).isEqualTo(8001L);
        assertThat(created.status()).isEqualTo("DRAFT");
        verify(minutesMapper).insert(any(MeetingMinutes.class));

        MeetingMinutes existing = minutes(8001L, "DRAFT", 100L);
        when(minutesMapper.selectByBooking(5001L)).thenReturn(existing);
        service.save(cmd);
        verify(minutesMapper).updateById(any(MeetingMinutes.class));

        existing.setStatus("PUBLISHED");
        assertThatThrownBy(() -> service.save(cmd))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.MINUTES_ALREADY_PUBLISHED.getCode());
    }

    @Test
    void publishTransitionsAndIsIdempotentRejected() {
        MeetingMinutes draft = minutes(8001L, "DRAFT", 100L);
        when(minutesMapper.selectByBooking(5001L)).thenReturn(draft);

        var dto = service.publish(new MinutesPublishCmd(5001L));
        assertThat(dto.status()).isEqualTo("PUBLISHED");
        assertThat(dto.publishedAt()).isNotNull();
        verify(minutesMapper).updateById(draft);

        assertThatThrownBy(() -> service.publish(new MinutesPublishCmd(5001L)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.MINUTES_ALREADY_PUBLISHED.getCode());
    }

    @Test
    void publishMissingMinutesThrowsNotFound() {
        when(minutesMapper.selectByBooking(5001L)).thenReturn(null);
        assertThatThrownBy(() -> service.publish(new MinutesPublishCmd(5001L)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.MINUTES_NOT_FOUND.getCode());
    }

    @Test
    void saveOnCancelledBookingRejected() {
        when(bookingMapper.selectById(5001L)).thenReturn(booking("CANCELLED"));
        assertThatThrownBy(() -> service.save(new MinutesSaveCmd(5001L, "x", List.of())))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.BOOKING_STATUS_INVALID.getCode());
        verify(minutesMapper, never()).insert(any(MeetingMinutes.class));
    }

    private static MeetingBooking booking(String status) {
        MeetingBooking booking = new MeetingBooking();
        booking.setId(5001L);
        booking.setOrganizerId(100L);
        booking.setAttendeeIds("[200]");
        booking.setStatus(status);
        return booking;
    }

    private static MeetingMinutes minutes(Long id, String status, Long authorId) {
        MeetingMinutes minutes = new MeetingMinutes();
        minutes.setId(id);
        minutes.setBookingId(5001L);
        minutes.setAuthorId(authorId);
        minutes.setStatus(status);
        minutes.setContent("内容");
        minutes.setActionItems("[]");
        return minutes;
    }
}
