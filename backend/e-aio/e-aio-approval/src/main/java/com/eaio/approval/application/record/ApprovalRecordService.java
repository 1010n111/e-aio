package com.eaio.approval.application.record;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.approval.api.dto.ApprovalRecordDTO;
import com.eaio.approval.api.dto.ApprovalRecordQuery;
import com.eaio.approval.domain.record.ApprovalRecord;
import com.eaio.approval.infrastructure.persistence.mapper.ApprovalRecordMapper;
import com.eaio.common.api.PageResult;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class ApprovalRecordService {

    private final ApprovalRecordMapper recordMapper;
    private final IdGenerator idGenerator;

    public ApprovalRecordService(ApprovalRecordMapper recordMapper, IdGenerator idGenerator) {
        this.recordMapper = recordMapper;
        this.idGenerator = idGenerator;
    }

    @Transactional(rollbackFor = Exception.class)
    public ApprovalRecord append(ApprovalRecord record) {
        if (record.getId() == null) {
            record.setId(idGenerator.nextId());
        }
        if (record.getCreatedAt() == null) {
            record.setCreatedAt(Instant.now());
        }
        recordMapper.insert(record);
        return record;
    }

    @Transactional(readOnly = true)
    public boolean existsAction(long instanceId, String action) {
        Long count = recordMapper.selectCount(new LambdaQueryWrapper<ApprovalRecord>()
                .eq(ApprovalRecord::getInstanceId, instanceId)
                .eq(ApprovalRecord::getAction, action));
        return count != null && count > 0;
    }

    @Transactional(readOnly = true)
    public List<ApprovalRecord> listByInstance(long instanceId) {
        return recordMapper.selectList(new LambdaQueryWrapper<ApprovalRecord>()
                .eq(ApprovalRecord::getInstanceId, instanceId)
                .orderByAsc(ApprovalRecord::getCreatedAt)
                .orderByAsc(ApprovalRecord::getId));
    }

    @Transactional(readOnly = true)
    public PageResult<ApprovalRecordDTO> getRecords(ApprovalRecordQuery query) {
        int pageNum = query == null || query.pageNum() <= 0 ? 1 : query.pageNum();
        int pageSize = query == null || query.pageSize() <= 0 ? 10 : Math.min(query.pageSize(), 200);
        LambdaQueryWrapper<ApprovalRecord> wrapper = new LambdaQueryWrapper<>();
        if (query != null) {
            if (query.instanceId() != null) {
                wrapper.eq(ApprovalRecord::getInstanceId, query.instanceId());
            }
            if (query.action() != null && !query.action().isBlank()) {
                wrapper.eq(ApprovalRecord::getAction, query.action().trim());
            }
            if (query.operatorId() != null) {
                wrapper.eq(ApprovalRecord::getOperatorId, query.operatorId());
            }
            if (query.from() != null) {
                wrapper.ge(ApprovalRecord::getCreatedAt, query.from());
            }
            if (query.to() != null) {
                wrapper.le(ApprovalRecord::getCreatedAt, query.to());
            }
        }
        wrapper.orderByDesc(ApprovalRecord::getCreatedAt).orderByDesc(ApprovalRecord::getId);
        Page<ApprovalRecord> page = recordMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<ApprovalRecordDTO> records = page.getRecords().stream().map(ApprovalRecordService::toDto).toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    public static ApprovalRecordDTO toDto(ApprovalRecord record) {
        List<Long> attachments;
        try {
            attachments = record.getAttachmentIds() == null || record.getAttachmentIds().isBlank()
                    ? List.of() : JsonUtils.toList(record.getAttachmentIds(), Long.class);
        } catch (RuntimeException ex) {
            attachments = List.of();
        }
        return new ApprovalRecordDTO(record.getId(), record.getInstanceId(), record.getTaskId(),
                record.getNodeKey(), record.getNodeName(), record.getAction(), record.getOperatorId(),
                record.getComment(), attachments, mapValue(record.getFormSnapshot()),
                mapValue(record.getDetail()), record.getCreatedAt());
    }

    private static Map<String, Object> mapValue(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            Map<String, Object> map = JsonUtils.toMap(json);
            return map == null ? null : new LinkedHashMap<>(map);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
