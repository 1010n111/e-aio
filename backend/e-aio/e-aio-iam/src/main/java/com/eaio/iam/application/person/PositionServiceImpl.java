package com.eaio.iam.application.person;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.OrgPositionAssignCmd;
import com.eaio.iam.api.dto.OrgPositionUnassignCmd;
import com.eaio.iam.api.dto.PositionDTO;
import com.eaio.iam.api.dto.PositionQuery;
import com.eaio.iam.api.dto.PositionSaveCmd;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.infrastructure.persistence.entity.OrgNode;
import com.eaio.iam.infrastructure.persistence.entity.OrgPosition;
import com.eaio.iam.infrastructure.persistence.entity.Position;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.OrgPositionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.PositionMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class PositionServiceImpl {

    private final PositionMapper positionMapper;
    private final OrgPositionMapper orgPositionMapper;
    private final OrgNodeMapper orgNodeMapper;
    private final IdGenerator idGenerator;

    public PositionServiceImpl(PositionMapper positionMapper, OrgPositionMapper orgPositionMapper,
                              OrgNodeMapper orgNodeMapper, IdGenerator idGenerator) {
        this.positionMapper = positionMapper;
        this.orgPositionMapper = orgPositionMapper;
        this.orgNodeMapper = orgNodeMapper;
        this.idGenerator = idGenerator;
    }

    public PositionDTO get(long id) {
        Position position = positionMapper.selectById(id);
        if (position == null || Boolean.TRUE.equals(position.getDeleted())) {
            return null;
        }
        return toDto(position);
    }

    public PageResult<PositionDTO> getPage(PositionQuery query) {
        int pageNum = Math.max(1, query == null ? 1 : query.pageNum());
        int pageSize = Math.min(200, Math.max(1, query == null ? 20 : query.pageSize()));
        LambdaQueryWrapper<Position> wrapper = new LambdaQueryWrapper<Position>().eq(Position::getDeleted, false);
        if (query != null) {
            if (query.keyword() != null && !query.keyword().isBlank()) {
                wrapper.and(w -> w.like(Position::getCode, query.keyword())
                        .or().like(Position::getName, query.keyword()));
            }
            if (query.status() != null && !query.status().isBlank()) {
                wrapper.eq(Position::getStatus, query.status());
            }
        }
        applyOrder(wrapper, query == null ? null : query.orderBy());
        Page<Position> page = positionMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        return PageResult.from(pageNum, pageSize, page.getTotal(),
                page.getRecords().stream().map(this::toDto).toList());
    }

    @Transactional
    public long add(PositionSaveCmd cmd) {
        String code = requireText(cmd.code(), "岗位编码不能为空");
        String name = requireText(cmd.name(), "岗位名称不能为空");
        String status = normalizeStatus(cmd.status());
        if (positionMapper.selectCount(new LambdaQueryWrapper<Position>()
                .eq(Position::getCode, code).eq(Position::getDeleted, false)) > 0) {
            throw new BusinessException(IamErrorCode.ORG_CODE_DUPLICATED, "岗位编码已存在");
        }
        Instant now = Instant.now();
        Long operator = currentUserId();
        Position position = new Position();
        position.setId(idGenerator.nextId());
        position.setCode(code);
        position.setName(name);
        position.setPositionLevel(cmd.positionLevel() == null ? null : cmd.positionLevel().intValue());
        position.setHeadcountLimit(cmd.headcountLimit());
        position.setStatus(status);
        position.setSortOrder(0);
        position.setCreatedAt(now);
        position.setCreatedBy(operator);
        position.setUpdatedAt(now);
        position.setUpdatedBy(operator);
        position.setVersion(0);
        position.setDeleted(false);
        positionMapper.insert(position);
        return position.getId();
    }

    @Transactional
    public void up(PositionSaveCmd cmd) {
        if (cmd.id() == null) {
            throw new BusinessException(IamErrorCode.ORG_NOT_FOUND, "岗位不存在");
        }
        Position position = positionMapper.selectById(cmd.id());
        if (position == null || Boolean.TRUE.equals(position.getDeleted())) {
            throw new BusinessException(IamErrorCode.ORG_NOT_FOUND, "岗位不存在");
        }
        String code = requireText(cmd.code(), "岗位编码不能为空");
        String name = requireText(cmd.name(), "岗位名称不能为空");
        String status = normalizeStatus(cmd.status());
        if (positionMapper.selectCount(new LambdaQueryWrapper<Position>()
                .eq(Position::getCode, code).ne(Position::getId, position.getId())
                .eq(Position::getDeleted, false)) > 0) {
            throw new BusinessException(IamErrorCode.ORG_CODE_DUPLICATED, "岗位编码已存在");
        }
        positionMapper.update(null, new LambdaUpdateWrapper<Position>()
                .eq(Position::getId, position.getId())
                .set(Position::getCode, code)
                .set(Position::getName, name)
                .set(Position::getPositionLevel, cmd.positionLevel() == null ? null : cmd.positionLevel().intValue())
                .set(Position::getHeadcountLimit, cmd.headcountLimit())
                .set(Position::getStatus, status)
                .set(Position::getUpdatedAt, Instant.now())
                .set(Position::getUpdatedBy, currentUserId()));
    }

    @Transactional
    public void del(long id) {
        Position position = positionMapper.selectById(id);
        if (position == null || Boolean.TRUE.equals(position.getDeleted())) {
            throw new BusinessException(IamErrorCode.ORG_NOT_FOUND, "岗位不存在");
        }
        if (orgPositionMapper.selectCount(new LambdaQueryWrapper<OrgPosition>()
                .eq(OrgPosition::getPositionId, id).eq(OrgPosition::getDeleted, false)) > 0) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "岗位已挂载到组织，无法删除");
        }
        positionMapper.update(null, new LambdaUpdateWrapper<Position>()
                .eq(Position::getId, id)
                .set(Position::getDeleted, true)
                .set(Position::getUpdatedAt, Instant.now())
                .set(Position::getUpdatedBy, currentUserId()));
    }

    @Transactional
    public long assign(OrgPositionAssignCmd cmd) {
        OrgNode org = orgNodeMapper.selectById(cmd.orgId());
        if (org == null || Boolean.TRUE.equals(org.getDeleted())) {
            throw new BusinessException(IamErrorCode.ORG_NOT_FOUND);
        }
        Position position = positionMapper.selectById(cmd.positionId());
        if (position == null || Boolean.TRUE.equals(position.getDeleted())) {
            throw new BusinessException(IamErrorCode.ORG_NOT_FOUND, "岗位不存在");
        }
        String status = normalizeStatus(cmd.status());
        int headcount = cmd.headcount() == null ? 0 : cmd.headcount();
        Instant now = Instant.now();
        Long operator = currentUserId();
        OrgPosition existing = orgPositionMapper.selectOne(new LambdaQueryWrapper<OrgPosition>()
                .eq(OrgPosition::getOrgId, cmd.orgId()).eq(OrgPosition::getPositionId, cmd.positionId())
                .eq(OrgPosition::getDeleted, false).last("LIMIT 1"));
        if (existing != null) {
            orgPositionMapper.update(null, new LambdaUpdateWrapper<OrgPosition>()
                    .eq(OrgPosition::getId, existing.getId())
                    .set(OrgPosition::getHeadcount, headcount)
                    .set(OrgPosition::getStatus, status)
                    .set(OrgPosition::getUpdatedAt, now)
                    .set(OrgPosition::getUpdatedBy, operator));
            return existing.getId();
        }
        OrgPosition row = new OrgPosition();
        row.setId(idGenerator.nextId());
        row.setOrgId(cmd.orgId());
        row.setPositionId(cmd.positionId());
        row.setHeadcount(headcount);
        row.setStatus(status);
        row.setSortOrder(0);
        row.setCreatedAt(now);
        row.setCreatedBy(operator);
        row.setUpdatedAt(now);
        row.setUpdatedBy(operator);
        row.setVersion(0);
        row.setDeleted(false);
        orgPositionMapper.insert(row);
        return row.getId();
    }

    @Transactional
    public void unassign(OrgPositionUnassignCmd cmd) {
        LambdaUpdateWrapper<OrgPosition> update = new LambdaUpdateWrapper<OrgPosition>()
                .eq(OrgPosition::getOrgId, cmd.orgId())
                .eq(OrgPosition::getPositionId, cmd.positionId())
                .eq(OrgPosition::getDeleted, false)
                .set(OrgPosition::getDeleted, true)
                .set(OrgPosition::getUpdatedAt, Instant.now())
                .set(OrgPosition::getUpdatedBy, currentUserId());
        orgPositionMapper.update(null, update);
    }

    private PositionDTO toDto(Position position) {
        return new PositionDTO(position.getId(), position.getCode(), position.getName(),
                position.getPositionLevel() == null ? null : position.getPositionLevel().shortValue(),
                position.getHeadcountLimit(), position.getStatus());
    }

    private void applyOrder(LambdaQueryWrapper<Position> wrapper, String orderBy) {
        String key = "sortOrder";
        boolean desc = false;
        if (orderBy != null && !orderBy.isBlank()) {
            String[] parts = orderBy.trim().split("\\s+");
            key = parts[0];
            desc = parts.length > 1 && "desc".equalsIgnoreCase(parts[1]);
        }
        switch (key) {
            case "code" -> {
                if (desc) {
                    wrapper.orderByDesc(Position::getCode);
                } else {
                    wrapper.orderByAsc(Position::getCode);
                }
            }
            case "name" -> {
                if (desc) {
                    wrapper.orderByDesc(Position::getName);
                } else {
                    wrapper.orderByAsc(Position::getName);
                }
            }
            case "positionLevel" -> {
                if (desc) {
                    wrapper.orderByDesc(Position::getPositionLevel);
                } else {
                    wrapper.orderByAsc(Position::getPositionLevel);
                }
            }
            case "headcountLimit" -> {
                if (desc) {
                    wrapper.orderByDesc(Position::getHeadcountLimit);
                } else {
                    wrapper.orderByAsc(Position::getHeadcountLimit);
                }
            }
            case "status" -> {
                if (desc) {
                    wrapper.orderByDesc(Position::getStatus);
                } else {
                    wrapper.orderByAsc(Position::getStatus);
                }
            }
            case "createdAt" -> {
                if (desc) {
                    wrapper.orderByDesc(Position::getCreatedAt);
                } else {
                    wrapper.orderByAsc(Position::getCreatedAt);
                }
            }
            default -> {
                if (desc) {
                    wrapper.orderByDesc(Position::getSortOrder);
                } else {
                    wrapper.orderByAsc(Position::getSortOrder);
                }
            }
        }
        wrapper.orderByAsc(Position::getId);
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, message);
        }
        return value.trim();
    }

    private static String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return "ENABLED";
        }
        if (!"ENABLED".equals(status) && !"DISABLED".equals(status)) {
            throw new BusinessException(IamErrorCode.AUTHZ_CONFIG_INVALID, "岗位状态不合法");
        }
        return status;
    }

    private static Long currentUserId() {
        return TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
    }
}
