package com.eaio.oa.meeting;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.audit.api.AuditAction;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.AttendeeDTO;
import com.eaio.oa.api.dto.MeetingBookCmd;
import com.eaio.oa.api.dto.MeetingBookingDTO;
import com.eaio.oa.api.dto.MeetingPageQuery;
import com.eaio.oa.api.dto.MeetingTimelineDTO;
import com.eaio.oa.api.dto.MeetingTimelineQuery;
import com.eaio.oa.api.dto.MeetingTimelineSlotDTO;
import com.eaio.oa.support.OaAuditSupport;
import com.eaio.oa.support.OaRedisLock;
import com.eaio.oa.todo.TodoAggregator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class MeetingService {

    public static final String STATUS_BOOKED = "BOOKED";
    public static final String STATUS_CANCELLED = "CANCELLED";
    public static final String STATUS_FINISHED = "FINISHED";
    private static final long MAX_BOOKING_HOURS = 24L;
    private static final int MAX_ATTENDEES = 200;

    private final MeetingBookingMapper bookingMapper;
    private final MeetingRoomMapper roomMapper;
    private final MeetingMinutesMapper minutesMapper;
    private final MeetingBookingTxService txService;
    private final OaRedisLock redisLock;
    private final UserApi userApi;
    private final TenantCtxProvider tenantCtxProvider;
    private final MeetingJsonSupport jsonSupport;
    private final OaAuditSupport auditSupport;

    public MeetingService(MeetingBookingMapper bookingMapper, MeetingRoomMapper roomMapper,
            MeetingMinutesMapper minutesMapper, MeetingBookingTxService txService, OaRedisLock redisLock,
            UserApi userApi, TenantCtxProvider tenantCtxProvider, MeetingJsonSupport jsonSupport,
            OaAuditSupport auditSupport) {
        this.bookingMapper = bookingMapper;
        this.roomMapper = roomMapper;
        this.minutesMapper = minutesMapper;
        this.txService = txService;
        this.redisLock = redisLock;
        this.userApi = userApi;
        this.tenantCtxProvider = tenantCtxProvider;
        this.jsonSupport = jsonSupport;
        this.auditSupport = auditSupport;
    }

    @Transactional(readOnly = true)
    public PageResult<MeetingBookingDTO> page(MeetingPageQuery query) {
        long userId = requireUserId();
        Long orgId = currentOrgId();
        MeetingPageQuery effective = query == null
                ? new MeetingPageQuery("ORGANIZED", null, null, 1, 10) : query;
        int pageNum = effective.pageNum() <= 0 ? 1 : effective.pageNum();
        int pageSize = effective.pageSize() <= 0 ? 10 : Math.min(effective.pageSize(), 100);
        String scope = hasText(effective.scope()) ? effective.scope().trim().toUpperCase() : "ORGANIZED";
        LambdaQueryWrapper<MeetingBooking> wrapper = new LambdaQueryWrapper<>();
        applyScope(wrapper, scope, userId, orgId);
        if (hasText(effective.status())) {
            wrapper.eq(MeetingBooking::getStatus, effective.status().trim().toUpperCase());
        }
        String keyword = escapeKeyword(effective.keyword());
        if (keyword != null) {
            wrapper.apply("title LIKE {0} ESCAPE '\\'", "%" + keyword + "%");
        }
        wrapper.orderByDesc(MeetingBooking::getStartTime);
        Page<MeetingBooking> page = bookingMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<MeetingBookingDTO> records = page.getRecords().stream().map(this::toDto).toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    @Transactional(readOnly = true)
    public MeetingBookingDTO get(Long id) {
        MeetingBooking booking = loadBooking(id);
        long userId = requireUserId();
        if (!canAccess(booking, userId)) {
            throw new BusinessException(OaErrorCode.BOOKING_NOT_FOUND);
        }
        return toDto(booking);
    }

    @Transactional(readOnly = true)
    public MeetingTimelineDTO timeline(MeetingTimelineQuery query) {
        if (query == null || query.roomId() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        MeetingRoom room = roomMapper.selectById(query.roomId());
        if (room == null) {
            throw new BusinessException(OaErrorCode.ROOM_NOT_FOUND);
        }
        LocalDate date = query.date() == null ? LocalDate.now(ZoneOffset.UTC) : query.date();
        Instant dayStart = date.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant dayEnd = dayStart.plus(1, java.time.temporal.ChronoUnit.DAYS);
        List<MeetingBooking> bookings = bookingMapper.selectTimeline(room.getId(), dayStart, dayEnd);
        List<MeetingTimelineSlotDTO> slots = buildSlots(dayStart, dayEnd, bookings);
        return new MeetingTimelineDTO(room.getId(), date, slots);
    }

    public MeetingBookingDTO book(MeetingBookCmd cmd) {
        if (cmd == null || cmd.roomId() == null || !hasText(cmd.title())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        long userId = requireUserId();
        Long orgId = currentOrgId();
        MeetingRoom room = roomMapper.selectById(cmd.roomId());
        if (room == null) {
            throw new BusinessException(OaErrorCode.ROOM_NOT_FOUND);
        }
        if (MeetingRoomService.STATUS_DISABLED.equals(room.getStatus())) {
            throw new BusinessException(OaErrorCode.ROOM_DISABLED);
        }
        validateTime(cmd.startTime(), cmd.endTime());
        List<Long> attendees = normalizeAttendees(cmd.attendeeIds(), userId);
        if (attendees.size() > MAX_ATTENDEES) {
            throw new BusinessException(OaErrorCode.BOOKING_ATTENDEE_INVALID);
        }
        validateAttendeesExist(attendees);

        Optional<OaRedisLock.LockHandle> lock = redisLock.tryLock(
                Duration.ofSeconds(10), Duration.ofSeconds(2), "oa", "room", String.valueOf(room.getId()));
        if (lock.isEmpty()) {
            throw new BusinessException(OaErrorCode.ROOM_BOOKING_CONFLICT);
        }
        try (OaRedisLock.LockHandle handle = lock.get()) {
            MeetingBooking booking = txService.createBooking(cmd, room, userId, orgId, attendees);
            auditSupport.record(userId, orgId, "MEETING_BOOKING", booking.getId(), AuditAction.CREATE,
                    "预定会议室：" + booking.getTitle(), null);
            return toDto(booking);
        }
    }

    @Transactional
    public void cancel(Long id) {
        MeetingBooking booking = loadBooking(id);
        long userId = requireUserId();
        if (!userIdEquals(booking.getOrganizerId(), userId) && !hasAuthority("oa:meeting:cancel")) {
            throw new BusinessException(OaErrorCode.BOOKING_NOT_FOUND);
        }
        if (!STATUS_BOOKED.equals(booking.getStatus())) {
            throw new BusinessException(OaErrorCode.BOOKING_STATUS_INVALID);
        }
        txService.cancelBooking(booking, userId);
        auditSupport.record(userId, currentOrgId(), "MEETING_BOOKING", id, AuditAction.UPDATE,
                "取消会议预定：" + booking.getTitle(), null);
    }

    public boolean isOrganizer(Long bookingId) {
        if (bookingId == null) {
            return false;
        }
        MeetingBooking booking = bookingMapper.selectById(bookingId);
        return booking != null && userIdEquals(booking.getOrganizerId(), currentUserIdQuietly());
    }

    public int finishExpired() {
        return bookingMapper.finishExpired(Instant.now());
    }

    @Transactional(readOnly = true)
    public MeetingBooking loadBooking(Long id) {
        if (id == null) {
            throw new BusinessException(OaErrorCode.BOOKING_NOT_FOUND);
        }
        MeetingBooking booking = bookingMapper.selectById(id);
        if (booking == null) {
            throw new BusinessException(OaErrorCode.BOOKING_NOT_FOUND);
        }
        return booking;
    }

    private void validateTime(Instant start, Instant end) {
        if (start == null || end == null || !end.isAfter(start)
                || Duration.between(start, end).compareTo(Duration.ofHours(MAX_BOOKING_HOURS)) > 0) {
            throw new BusinessException(OaErrorCode.BOOKING_TIME_INVALID);
        }
    }

    private List<Long> normalizeAttendees(List<Long> raw, long organizerId) {
        if (raw == null) {
            return List.of();
        }
        return raw.stream()
                .filter(java.util.Objects::nonNull)
                .filter(id -> id != organizerId)
                .collect(Collectors.toCollection(LinkedHashSet::new))
                .stream().toList();
    }

    private void validateAttendeesExist(List<Long> attendees) {
        if (attendees.isEmpty()) {
            return;
        }
        List<UserBriefDTO> users = userApi.batchGet(attendees);
        Set<Long> existing = users == null ? Set.of()
                : users.stream().map(UserBriefDTO::id).collect(Collectors.toSet());
        if (!existing.containsAll(attendees)) {
            throw new BusinessException(OaErrorCode.BOOKING_ATTENDEE_INVALID);
        }
    }

    private void applyScope(LambdaQueryWrapper<MeetingBooking> wrapper, String scope, long userId, Long orgId) {
        switch (scope) {
            case "PARTICIPATED" -> wrapper.apply("attendee_ids @> CAST({0} AS jsonb)",
                    "[" + userId + "]");
            case "ALL" -> wrapper.inSql(MeetingBooking::getRoomId,
                    "SELECT id FROM eaio_oa.meeting_room WHERE deleted = FALSE"
                            + " AND (org_id = 0 OR org_id = " + (orgId == null ? 0L : orgId) + ")");
            default -> wrapper.eq(MeetingBooking::getOrganizerId, userId);
        }
    }

    private List<MeetingTimelineSlotDTO> buildSlots(Instant dayStart, Instant dayEnd,
            List<MeetingBooking> bookings) {
        List<MeetingBooking> sorted = bookings.stream()
                .sorted(java.util.Comparator.comparing(MeetingBooking::getStartTime))
                .toList();
        List<MeetingTimelineSlotDTO> slots = new ArrayList<>();
        Instant cursor = dayStart;
        for (MeetingBooking booking : sorted) {
            Instant slotStart = booking.getStartTime().isBefore(dayStart) ? dayStart : booking.getStartTime();
            Instant slotEnd = booking.getEndTime().isAfter(dayEnd) ? dayEnd : booking.getEndTime();
            if (!slotStart.isAfter(cursor)) {
                cursor = slotStart;
            }
            if (cursor.isBefore(slotStart)) {
                slots.add(new MeetingTimelineSlotDTO(cursor, slotStart, false, null, null, null));
            }
            if (slotEnd.isAfter(slotStart)) {
                slots.add(new MeetingTimelineSlotDTO(slotStart, slotEnd, true, booking.getId(),
                        booking.getTitle(), booking.getOrganizerId()));
            }
            if (slotEnd.isAfter(cursor)) {
                cursor = slotEnd;
            }
        }
        if (cursor.isBefore(dayEnd)) {
            slots.add(new MeetingTimelineSlotDTO(cursor, dayEnd, false, null, null, null));
        }
        return slots;
    }

    private boolean canAccess(MeetingBooking booking, long userId) {
        if (userIdEquals(booking.getOrganizerId(), userId)) {
            return true;
        }
        if (jsonSupport.readIds(booking.getAttendeeIds()).contains(userId)) {
            return true;
        }
        return hasAuthority("oa:meeting:cancel") || hasAuthority("oa:meeting:minutes");
    }

    private MeetingBookingDTO toDto(MeetingBooking booking) {
        List<Long> attendeeIds = jsonSupport.readIds(booking.getAttendeeIds());
        Set<Long> userIds = new HashSet<>();
        userIds.add(booking.getOrganizerId());
        userIds.addAll(attendeeIds);
        Map<Long, String> names = loadNames(userIds);
        MeetingRoom room = roomMapper.selectById(booking.getRoomId());
        List<AttendeeDTO> attendees = attendeeIds.stream()
                .map(id -> new AttendeeDTO(id, names.get(id)))
                .toList();
        boolean hasMinutes = minutesMapper.selectByBooking(booking.getId()) != null;
        return new MeetingBookingDTO(booking.getId(), booking.getRoomId(),
                room == null ? null : room.getName(), booking.getTitle(), booking.getOrganizerId(),
                names.get(booking.getOrganizerId()), booking.getStartTime(), booking.getEndTime(),
                attendeeIds, attendees, booking.getRemark(), booking.getStatus(), hasMinutes);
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

    private boolean hasAuthority(String code) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> code.equals(authority.getAuthority()));
    }

    private Long currentOrgId() {
        return tenantCtxProvider.current().map(TenantContext::orgId).orElse(null);
    }

    private long requireUserId() {
        return tenantCtxProvider.current().map(TenantContext::userId)
                .orElseThrow(() -> new BusinessException(OaErrorCode.BOOKING_NOT_FOUND));
    }

    private long currentUserIdQuietly() {
        return tenantCtxProvider.current().map(TenantContext::userId).orElse(0L);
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
}
