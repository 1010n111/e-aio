package com.eaio.mdm.application.event;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.mdm.api.MdDistributionApi;
import com.eaio.mdm.api.MdOperation;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.MdChangeFeedAckCmd;
import com.eaio.mdm.api.dto.MdChangeFeedItemDTO;
import com.eaio.mdm.api.dto.MdChangeFeedPageDTO;
import com.eaio.mdm.api.dto.MdChangeFeedQuery;
import com.eaio.mdm.domain.event.MdChangeFeed;
import com.eaio.mdm.domain.event.MdDistributionCursor;
import com.eaio.mdm.infrastructure.persistence.mapper.MdChangeFeedMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdDistributionCursorMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class FeedService implements MdDistributionApi {

    static final int DEFAULT_LIMIT = 200;
    static final int MAX_LIMIT = 500;
    static final int CLEANUP_BATCH = 5000;
    private static final Pattern TARGET_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._:-]{0,63}$");

    private final MdChangeFeedMapper feedMapper;
    private final MdDistributionCursorMapper cursorMapper;
    private final IdGenerator idGenerator;
    private final long retentionDays;

    public FeedService(MdChangeFeedMapper feedMapper, MdDistributionCursorMapper cursorMapper, IdGenerator idGenerator,
            @Value("${eaio.mdm.feed.retention-days:90}") long retentionDays) {
        this.feedMapper = feedMapper;
        this.cursorMapper = cursorMapper;
        this.idGenerator = idGenerator;
        this.retentionDays = retentionDays;
    }

    @Override
    public MdChangeFeedPageDTO pull(MdChangeFeedQuery query) {
        if (query == null) {
            throw new BusinessException(MdmErrorCode.MDM_FEED_TARGET_INVALID);
        }
        requireTarget(query.targetCode());
        Integer rawLimit = query.limit();
        int limit = rawLimit == null ? DEFAULT_LIMIT : rawLimit;
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "limit 必须在 1..500 之间");
        }
        long cursor = resolvePullCursor(query.targetCode(), query.cursorId());
        List<MdChangeFeed> rows = feedMapper.selectList(new LambdaQueryWrapper<MdChangeFeed>()
                .gt(MdChangeFeed::getId, cursor)
                .orderByAsc(MdChangeFeed::getId)
                .last("LIMIT " + (limit + 1)));
        boolean hasMore = rows.size() > limit;
        List<MdChangeFeedItemDTO> items = new ArrayList<>(Math.min(rows.size(), limit));
        for (int i = 0; i < rows.size() && i < limit; i++) {
            items.add(toItem(rows.get(i)));
        }
        Long nextCursorId = items.isEmpty() ? cursor : items.get(items.size() - 1).feedId();
        return new MdChangeFeedPageDTO(items, nextCursorId, hasMore);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void ack(MdChangeFeedAckCmd cmd) {
        if (cmd == null) {
            throw new BusinessException(MdmErrorCode.MDM_FEED_TARGET_INVALID);
        }
        requireTarget(cmd.targetCode());
        Long cursorId = cmd.cursorId();
        if (cursorId == null || cursorId < 0) {
            throw new BusinessException(MdmErrorCode.MDM_FEED_CURSOR_INVALID);
        }
        Long maxIdValue = feedMapper.selectMaxId();
        long maxId = maxIdValue == null ? 0L : maxIdValue;
        if (cursorId > maxId) {
            throw new BusinessException(MdmErrorCode.MDM_FEED_CURSOR_INVALID);
        }
        MdDistributionCursor cursor = findCursor(cmd.targetCode());
        long current = cursor == null || cursor.getLastFeedId() == null ? 0L : cursor.getLastFeedId();
        if (cursorId <= current) {
            return;
        }
        cursorMapper.advanceCursor(idGenerator.nextId(), cmd.targetCode(), cursorId, Instant.now());
    }

    @Transactional(rollbackFor = Exception.class)
    public int cleanupExpired() {
        Instant cutoff = Instant.now().minus(Duration.ofDays(retentionDays));
        int total = 0;
        while (true) {
            int deleted = feedMapper.deleteExpiredBatch(cutoff, CLEANUP_BATCH);
            total += deleted;
            if (deleted < CLEANUP_BATCH) {
                return total;
            }
        }
    }

    private long resolvePullCursor(String targetCode, Long cursorId) {
        if (cursorId != null) {
            if (cursorId < 0) {
                throw new BusinessException(MdmErrorCode.MDM_FEED_CURSOR_INVALID);
            }
            return cursorId;
        }
        MdDistributionCursor cursor = findCursor(targetCode);
        return cursor == null || cursor.getLastFeedId() == null ? 0L : cursor.getLastFeedId();
    }

    private MdDistributionCursor findCursor(String targetCode) {
        return cursorMapper.selectOne(new LambdaQueryWrapper<MdDistributionCursor>()
                .eq(MdDistributionCursor::getTargetCode, targetCode));
    }

    private void requireTarget(String targetCode) {
        if (targetCode == null || !TARGET_PATTERN.matcher(targetCode).matches()) {
            throw new BusinessException(MdmErrorCode.MDM_FEED_TARGET_INVALID);
        }
    }

    private MdChangeFeedItemDTO toItem(MdChangeFeed feed) {
        return new MdChangeFeedItemDTO(feed.getId(), feed.getEventId(), feed.getTypeCode(), feed.getInstanceId(),
                feed.getCode(), MdOperation.valueOf(feed.getOperation()), feed.getOrgId(),
                JsonUtils.toMap(feed.getPayloadJson()), feed.getOccurredAt());
    }
}
