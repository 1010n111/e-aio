package com.eaio.oa.meeting;

import java.time.Instant;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.audit.api.AuditAction;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.MeetingRoomDTO;
import com.eaio.oa.api.dto.MeetingRoomQuery;
import com.eaio.oa.api.dto.MeetingRoomSaveCmd;
import com.eaio.oa.support.OaAuditSupport;
import com.eaio.oa.todo.TodoAggregator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class MeetingRoomService {

    public static final String STATUS_ENABLED = "ENABLED";
    public static final String STATUS_DISABLED = "DISABLED";

    private final MeetingRoomMapper roomMapper;
    private final TenantCtxProvider tenantCtxProvider;
    private final IdGenerator idGenerator;
    private final OaAuditSupport auditSupport;

    public MeetingRoomService(MeetingRoomMapper roomMapper, TenantCtxProvider tenantCtxProvider,
            IdGenerator idGenerator, OaAuditSupport auditSupport) {
        this.roomMapper = roomMapper;
        this.tenantCtxProvider = tenantCtxProvider;
        this.idGenerator = idGenerator;
        this.auditSupport = auditSupport;
    }

    @Transactional(readOnly = true)
    public PageResult<MeetingRoomDTO> page(MeetingRoomQuery query) {
        long userId = requireUserId();
        Long orgId = currentOrgId();
        MeetingRoomQuery effective = query == null
                ? new MeetingRoomQuery(null, null, 1, 10) : query;
        int pageNum = effective.pageNum() <= 0 ? 1 : effective.pageNum();
        int pageSize = effective.pageSize() <= 0 ? 10 : Math.min(effective.pageSize(), 100);
        LambdaQueryWrapper<MeetingRoom> wrapper = new LambdaQueryWrapper<>();
        wrapper.and(w -> w.eq(MeetingRoom::getOrgId, 0L)
                .or().eq(MeetingRoom::getOrgId, orgId == null ? 0L : orgId));
        if (hasText(effective.status())) {
            wrapper.eq(MeetingRoom::getStatus, effective.status().trim());
        }
        String keyword = escapeKeyword(effective.keyword());
        if (keyword != null) {
            wrapper.and(k -> k.apply("code LIKE {0} ESCAPE '\\'", "%" + keyword + "%")
                    .or().apply("name LIKE {0} ESCAPE '\\'", "%" + keyword + "%")
                    .or().apply("location LIKE {0} ESCAPE '\\'", "%" + keyword + "%"));
        }
        wrapper.orderByDesc(MeetingRoom::getId);
        Page<MeetingRoom> page = roomMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<MeetingRoomDTO> records = page.getRecords().stream().map(this::toDto).toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    @Transactional
    public MeetingRoomDTO save(MeetingRoomSaveCmd cmd) {
        if (cmd == null || !hasText(cmd.code()) || !hasText(cmd.name())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        long userId = requireUserId();
        Long orgId = currentOrgId();
        String code = cmd.code().trim();
        String status = hasText(cmd.status()) ? cmd.status().trim().toUpperCase() : STATUS_ENABLED;
        if (!STATUS_ENABLED.equals(status) && !STATUS_DISABLED.equals(status)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        Instant now = Instant.now();
        MeetingRoom room;
        if (cmd.id() == null) {
            MeetingRoom duplicate = roomMapper.selectByCode(code);
            if (duplicate != null) {
                throw new BusinessException(OaErrorCode.ROOM_CODE_DUPLICATE);
            }
            room = new MeetingRoom();
            room.setId(idGenerator.nextId());
            room.setCode(code);
            room.setName(cmd.name().trim());
            room.setOrgId(cmd.orgId() != null ? cmd.orgId() : (orgId == null ? 0L : orgId));
            room.setCapacity(cmd.capacity());
            room.setLocation(cmd.location());
            room.setEquipment(cmd.equipment());
            room.setStatus(status);
            room.setCreatedAt(now);
            room.setCreatedBy(userId);
            room.setUpdatedAt(now);
            room.setUpdatedBy(userId);
            room.setVersion(0);
            room.setDeleted(false);
            roomMapper.insert(room);
            auditSupport.record(userId, room.getOrgId(), "MEETING_ROOM", room.getId(), AuditAction.CREATE,
                    "新建会议室：" + room.getName(), null);
        } else {
            room = load(cmd.id());
            MeetingRoom duplicate = roomMapper.selectByCode(code);
            if (duplicate != null && !duplicate.getId().equals(room.getId())) {
                throw new BusinessException(OaErrorCode.ROOM_CODE_DUPLICATE);
            }
            room.setCode(code);
            room.setName(cmd.name().trim());
            if (cmd.orgId() != null) {
                room.setOrgId(cmd.orgId());
            }
            room.setCapacity(cmd.capacity());
            room.setLocation(cmd.location());
            room.setEquipment(cmd.equipment());
            room.setStatus(status);
            room.setUpdatedAt(now);
            room.setUpdatedBy(userId);
            roomMapper.updateById(room);
            auditSupport.record(userId, room.getOrgId(), "MEETING_ROOM", room.getId(), AuditAction.UPDATE,
                    "修改会议室：" + room.getName(), null);
        }
        return toDto(room);
    }

    @Transactional
    public void delete(Long id) {
        MeetingRoom room = load(id);
        long userId = requireUserId();
        long futureBookings = roomMapper.countFutureBookings(id, Instant.now());
        if (futureBookings > 0) {
            throw new BusinessException(OaErrorCode.ROOM_BOOKING_CONFLICT);
        }
        roomMapper.deleteById(id);
        auditSupport.record(userId, room.getOrgId(), "MEETING_ROOM", id, AuditAction.DELETE,
                "删除会议室：" + room.getName(), null);
    }

    @Transactional(readOnly = true)
    public MeetingRoom load(Long id) {
        if (id == null) {
            throw new BusinessException(OaErrorCode.ROOM_NOT_FOUND);
        }
        MeetingRoom room = roomMapper.selectById(id);
        if (room == null) {
            throw new BusinessException(OaErrorCode.ROOM_NOT_FOUND);
        }
        return room;
    }

    private MeetingRoomDTO toDto(MeetingRoom room) {
        return new MeetingRoomDTO(room.getId(), room.getCode(), room.getName(), room.getOrgId(),
                room.getCapacity(), room.getLocation(), room.getEquipment(), room.getStatus());
    }

    private Long currentOrgId() {
        return tenantCtxProvider.current().map(TenantContext::orgId).orElse(null);
    }

    private long requireUserId() {
        return tenantCtxProvider.current().map(TenantContext::userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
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
