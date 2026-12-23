package com.eaio.mdm.application.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FeedServiceTest {

    private MdChangeFeedMapper feedMapper;
    private MdDistributionCursorMapper cursorMapper;
    private IdGenerator idGenerator;
    private FeedService service;

    @BeforeEach
    void setUp() {
        feedMapper = mock(MdChangeFeedMapper.class);
        cursorMapper = mock(MdDistributionCursorMapper.class);
        idGenerator = mock(IdGenerator.class);
        when(idGenerator.nextId()).thenReturn(99L);
        service = new FeedService(feedMapper, cursorMapper, idGenerator, 90);
    }

    @Test
    @DisplayName("pull 无 cursorId 时使用该 target 已确认游标，按 id 升序多取一条判断 hasMore")
    void pullsFromStoredCursorWithHasMore() {
        when(cursorMapper.selectOne(any())).thenReturn(cursor("erp", 50L));
        when(feedMapper.selectList(any())).thenReturn(List.of(feed(51L), feed(52L), feed(53L)));

        MdChangeFeedPageDTO page = service.pull(new MdChangeFeedQuery("erp", null, 2));

        assertThat(page.items()).extracting(MdChangeFeedItemDTO::feedId).containsExactly(51L, 52L);
        assertThat(page.nextCursorId()).isEqualTo(52L);
        assertThat(page.hasMore()).isTrue();
        MdChangeFeedItemDTO first = page.items().get(0);
        assertThat(first.eventId()).isEqualTo("mdm-changed:1:51");
        assertThat(first.typeCode()).isEqualTo("material");
        assertThat(first.operation()).isEqualTo(MdOperation.UPDATE);
        assertThat(first.payload()).containsEntry("code", "M001");
    }

    @Test
    @DisplayName("pull 显式 cursorId 优先于游标表，空页 nextCursorId 返回原 cursor")
    void explicitCursorAndEmptyPage() {
        when(feedMapper.selectList(any())).thenReturn(List.of());

        MdChangeFeedPageDTO page = service.pull(new MdChangeFeedQuery("erp", 10L, 200));

        assertThat(page.items()).isEmpty();
        assertThat(page.nextCursorId()).isEqualTo(10L);
        assertThat(page.hasMore()).isFalse();
        verify(cursorMapper, never()).selectOne(any());
    }

    @Test
    @DisplayName("pull 校验 target 与 limit 边界")
    void validatesTargetAndLimit() {
        assertCode(() -> service.pull(null), MdmErrorCode.MDM_FEED_TARGET_INVALID.getCode());
        assertCode(() -> service.pull(new MdChangeFeedQuery("", null, 10)),
                MdmErrorCode.MDM_FEED_TARGET_INVALID.getCode());
        assertCode(() -> service.pull(new MdChangeFeedQuery("bad target", null, 10)),
                MdmErrorCode.MDM_FEED_TARGET_INVALID.getCode());
        assertCode(() -> service.pull(new MdChangeFeedQuery("erp", null, 0)), 10000);
        assertCode(() -> service.pull(new MdChangeFeedQuery("erp", null, 501)), 10000);
        assertCode(() -> service.pull(new MdChangeFeedQuery("erp", -1L, 10)),
                MdmErrorCode.MDM_FEED_CURSOR_INVALID.getCode());
    }

    @Test
    @DisplayName("ack 仅单调前进，超过最大 feed id 拒绝")
    void ackIsMonotonicAndBoundedByMaxFeedId() {
        when(feedMapper.selectMaxId()).thenReturn(100L);
        when(cursorMapper.selectOne(any())).thenReturn(cursor("erp", 50L));

        service.ack(new MdChangeFeedAckCmd("erp", 60L));
        verify(cursorMapper).advanceCursor(eq(99L), eq("erp"), eq(60L), any(Instant.class));

        service.ack(new MdChangeFeedAckCmd("erp", 50L));
        service.ack(new MdChangeFeedAckCmd("erp", 40L));
        verify(cursorMapper).advanceCursor(eq(99L), eq("erp"), eq(60L), any(Instant.class));

        assertCode(() -> service.ack(new MdChangeFeedAckCmd("erp", 101L)),
                MdmErrorCode.MDM_FEED_CURSOR_INVALID.getCode());
        assertCode(() -> service.ack(new MdChangeFeedAckCmd("erp", null)),
                MdmErrorCode.MDM_FEED_CURSOR_INVALID.getCode());
        assertCode(() -> service.ack(new MdChangeFeedAckCmd("?bad", 10L)),
                MdmErrorCode.MDM_FEED_TARGET_INVALID.getCode());
    }

    @Test
    @DisplayName("ack 在空 feed 表上拒绝大于 0 的游标")
    void ackRejectsPositiveCursorOnEmptyFeed() {
        when(feedMapper.selectMaxId()).thenReturn(null);
        when(cursorMapper.selectOne(any())).thenReturn(null);

        service.ack(new MdChangeFeedAckCmd("erp", 0L));
        verify(cursorMapper, never()).advanceCursor(anyLong(), any(), anyLong(), any(Instant.class));
        assertCode(() -> service.ack(new MdChangeFeedAckCmd("erp", 1L)),
                MdmErrorCode.MDM_FEED_CURSOR_INVALID.getCode());
    }

    @Test
    @DisplayName("清理按 5000 分批直到不足一批")
    void cleanupDeletesInBatches() {
        when(feedMapper.deleteExpiredBatch(any(Instant.class), eq(5000))).thenReturn(5000, 3);

        assertThat(service.cleanupExpired()).isEqualTo(5003);
        verify(feedMapper, org.mockito.Mockito.times(2)).deleteExpiredBatch(any(Instant.class), anyInt());
    }

    private void assertCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, int code) {
        assertThatThrownBy(action).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getCode()).isEqualTo(code));
    }

    private MdDistributionCursor cursor(String target, long lastFeedId) {
        MdDistributionCursor cursor = new MdDistributionCursor();
        cursor.setId(1L);
        cursor.setTargetCode(target);
        cursor.setLastFeedId(lastFeedId);
        return cursor;
    }

    private MdChangeFeed feed(long id) {
        MdChangeFeed feed = new MdChangeFeed();
        feed.setId(id);
        feed.setEventId("mdm-changed:1:" + id);
        feed.setTypeCode("material");
        feed.setInstanceId(1L);
        feed.setCode("M001");
        feed.setOperation("UPDATE");
        feed.setOrgId(2L);
        feed.setPayloadJson(JsonUtils.toJson(Map.of("code", "M001")));
        feed.setOccurredAt(Instant.parse("2026-12-23T10:00:00Z"));
        return feed;
    }
}
