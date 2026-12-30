package com.eaio.oa.meeting;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.eaio.audit.api.AuditAction;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.MeetingMinutesDTO;
import com.eaio.oa.api.dto.MinutesPublishCmd;
import com.eaio.oa.api.dto.MinutesSaveCmd;
import com.eaio.oa.support.OaAuditSupport;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class MinutesService {

    public static final String DRAFT = "DRAFT";
    public static final String PUBLISHED = "PUBLISHED";
    private static final String BOOKING_CANCELLED = "CANCELLED";

    private final MeetingMinutesMapper minutesMapper;
    private final MeetingBookingMapper bookingMapper;
    private final MeetingJsonSupport jsonSupport;
    private final UserApi userApi;
    private final TenantCtxProvider tenantCtxProvider;
    private final IdGenerator idGenerator;
    private final OaAuditSupport auditSupport;

    public MinutesService(MeetingMinutesMapper minutesMapper, MeetingBookingMapper bookingMapper,
            MeetingJsonSupport jsonSupport, UserApi userApi, TenantCtxProvider tenantCtxProvider,
            IdGenerator idGenerator, OaAuditSupport auditSupport) {
        this.minutesMapper = minutesMapper;
        this.bookingMapper = bookingMapper;
        this.jsonSupport = jsonSupport;
        this.userApi = userApi;
        this.tenantCtxProvider = tenantCtxProvider;
        this.idGenerator = idGenerator;
        this.auditSupport = auditSupport;
    }

    @Transactional(readOnly = true)
    public MeetingMinutesDTO get(Long bookingId) {
        if (bookingId == null) {
            throw new BusinessException(OaErrorCode.MINUTES_NOT_FOUND);
        }
        MeetingBooking booking = loadBooking(bookingId);
        long userId = requireUserId();
        boolean organizer = userIdEquals(booking.getOrganizerId(), userId);
        boolean participant = organizer
                || jsonSupport.readIds(booking.getAttendeeIds()).contains(userId);
        MeetingMinutes minutes = minutesMapper.selectByBooking(bookingId);
        if (minutes == null) {
            if (!participant) {
                throw new BusinessException(OaErrorCode.BOOKING_NOT_FOUND);
            }
            throw new BusinessException(OaErrorCode.MINUTES_NOT_FOUND);
        }
        boolean author = userIdEquals(minutes.getAuthorId(), userId);
        if (DRAFT.equals(minutes.getStatus())) {
            if (!author && !organizer) {
                throw new BusinessException(OaErrorCode.MINUTES_NOT_FOUND);
            }
        } else if (!participant && !author) {
            throw new BusinessException(OaErrorCode.BOOKING_NOT_FOUND);
        }
        return toDto(minutes);
    }

    @Transactional
    public MeetingMinutesDTO save(MinutesSaveCmd cmd) {
        if (cmd == null || cmd.bookingId() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        MeetingBooking booking = loadBooking(cmd.bookingId());
        long userId = requireUserId();
        ensureCanEdit(booking, userId);
        if (BOOKING_CANCELLED.equals(booking.getStatus())) {
            throw new BusinessException(OaErrorCode.BOOKING_STATUS_INVALID);
        }
        Instant now = Instant.now();
        MeetingMinutes minutes = minutesMapper.selectByBooking(booking.getId());
        if (minutes != null && PUBLISHED.equals(minutes.getStatus())) {
            throw new BusinessException(OaErrorCode.MINUTES_ALREADY_PUBLISHED);
        }
        boolean created = minutes == null;
        if (created) {
            minutes = new MeetingMinutes();
            minutes.setId(idGenerator.nextId());
            minutes.setBookingId(booking.getId());
            minutes.setAuthorId(userId);
            minutes.setStatus(DRAFT);
            minutes.setCreatedAt(now);
            minutes.setCreatedBy(userId);
            minutes.setVersion(0);
            minutes.setDeleted(false);
        }
        minutes.setContent(cmd.content() == null ? "" : cmd.content());
        minutes.setActionItems(jsonSupport.writeActionItems(cmd.actionItems()));
        minutes.setUpdatedAt(now);
        minutes.setUpdatedBy(userId);
        if (created) {
            minutesMapper.insert(minutes);
        } else {
            minutesMapper.updateById(minutes);
        }
        auditSupport.record(userId, currentOrgId(), "MEETING_MINUTES", minutes.getId(), AuditAction.UPDATE,
                "保存会议纪要草稿：booking=" + booking.getId(), null);
        return toDto(minutes);
    }

    @Transactional
    public MeetingMinutesDTO publish(MinutesPublishCmd cmd) {
        if (cmd == null || cmd.bookingId() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        MeetingBooking booking = loadBooking(cmd.bookingId());
        long userId = requireUserId();
        ensureCanEdit(booking, userId);
        if (BOOKING_CANCELLED.equals(booking.getStatus())) {
            throw new BusinessException(OaErrorCode.BOOKING_STATUS_INVALID);
        }
        MeetingMinutes minutes = minutesMapper.selectByBooking(booking.getId());
        if (minutes == null) {
            throw new BusinessException(OaErrorCode.MINUTES_NOT_FOUND);
        }
        if (PUBLISHED.equals(minutes.getStatus())) {
            throw new BusinessException(OaErrorCode.MINUTES_ALREADY_PUBLISHED);
        }
        minutes.setStatus(PUBLISHED);
        minutes.setPublishedAt(Instant.now());
        minutes.setUpdatedAt(Instant.now());
        minutes.setUpdatedBy(userId);
        minutesMapper.updateById(minutes);
        auditSupport.record(userId, currentOrgId(), "MEETING_MINUTES", minutes.getId(), AuditAction.UPDATE,
                "发布会议纪要：booking=" + booking.getId(), null);
        return toDto(minutes);
    }

    public boolean isOrganizer(Long bookingId) {
        if (bookingId == null) {
            return false;
        }
        MeetingBooking booking = bookingMapper.selectById(bookingId);
        return booking != null && userIdEquals(booking.getOrganizerId(), currentUserIdQuietly());
    }

    private void ensureCanEdit(MeetingBooking booking, long userId) {
        if (userIdEquals(booking.getOrganizerId(), userId)) {
            return;
        }
        if (!hasAuthority("oa:meeting:minutes")) {
            throw new BusinessException(OaErrorCode.BOOKING_NOT_FOUND);
        }
    }

    private MeetingBooking loadBooking(Long bookingId) {
        MeetingBooking booking = bookingMapper.selectById(bookingId);
        if (booking == null) {
            throw new BusinessException(OaErrorCode.BOOKING_NOT_FOUND);
        }
        return booking;
    }

    private MeetingMinutesDTO toDto(MeetingMinutes minutes) {
        String authorName = loadNames(Set.of(minutes.getAuthorId())).get(minutes.getAuthorId());
        return new MeetingMinutesDTO(minutes.getId(), minutes.getBookingId(), minutes.getContent(),
                jsonSupport.readActionItems(minutes.getActionItems()), minutes.getAuthorId(), authorName,
                minutes.getStatus(), minutes.getPublishedAt());
    }

    private Map<Long, String> loadNames(Set<Long> userIds) {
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

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
