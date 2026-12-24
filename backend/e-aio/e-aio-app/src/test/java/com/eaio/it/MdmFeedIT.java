package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.Map;

import javax.sql.DataSource;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.mdm.api.MdDistributionApi;
import com.eaio.mdm.api.MdOperation;
import com.eaio.mdm.api.MdVisibility;
import com.eaio.mdm.api.dto.MasterDataCreateCmd;
import com.eaio.mdm.api.dto.MasterDataDTO;
import com.eaio.mdm.api.dto.MdChangeFeedAckCmd;
import com.eaio.mdm.api.dto.MdChangeFeedPageDTO;
import com.eaio.mdm.api.dto.MdChangeFeedQuery;
import com.eaio.mdm.application.event.FeedService;
import com.eaio.mdm.application.instance.MdmInstanceService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class MdmFeedIT extends IntegrationTestBase {

    @Autowired
    private MdDistributionApi distributionApi;

    @Autowired
    private FeedService feedService;

    @Autowired
    private MdmInstanceService instanceService;

    @Autowired
    private DataSource dataSource;

    @Test
    @DisplayName("pull 按 cursor 翻页不推进游标；ack 单调推进并按 target 游标续拉")
    void pullAndAckFlow() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        String suffix = Long.toString(System.nanoTime());
        String target = "it-" + suffix;
        long maxBefore = jdbc.queryForObject("select coalesce(max(id), 0) from eaio_mdm.md_change_feed", Long.class);
        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put("subject_type", "ASSET");
        attrs.put("direction", "DEBIT");
        MasterDataDTO created = withTenant(null, () -> instanceService.create(new MasterDataCreateCmd(
                "account_subject", "FD" + suffix, "分发科目" + suffix, null, MdVisibility.GLOBAL, attrs, "it")));
        withTenant(null, () -> instanceService.submit(created.id(), "生效"));
        withTenant(null, () -> instanceService.disable(created.id(), "停用"));

        MdChangeFeedPageDTO first = distributionApi.pull(new MdChangeFeedQuery(target, maxBefore, 1));
        assertThat(first.items()).hasSize(1);
        assertThat(first.hasMore()).isTrue();
        assertThat(first.items().get(0).instanceId()).isEqualTo(created.id());
        assertThat(first.items().get(0).operation()).isEqualTo(MdOperation.CREATE);
        assertThat(first.items().get(0).payload()).containsEntry("typeCode", "account_subject");
        long cursor = first.nextCursorId();
        assertThat(cursor).isGreaterThan(maxBefore);

        MdChangeFeedPageDTO second = distributionApi.pull(new MdChangeFeedQuery(target, cursor, 1));
        assertThat(second.items()).hasSize(1);
        assertThat(second.items().get(0).operation()).isEqualTo(MdOperation.DISABLE);
        assertThat(second.hasMore()).isFalse();
        long finalCursor = second.nextCursorId();
        assertThat(finalCursor).isGreaterThan(cursor);

        MdChangeFeedPageDTO tail = distributionApi.pull(new MdChangeFeedQuery(target, finalCursor, 500));
        assertThat(tail.items()).isEmpty();
        assertThat(tail.nextCursorId()).isEqualTo(finalCursor);
        assertThat(tail.hasMore()).isFalse();
        assertThat(jdbc.queryForObject("select count(*) from eaio_mdm.md_distribution_cursor where target_code = ?",
                Integer.class, target)).isZero();

        distributionApi.ack(new MdChangeFeedAckCmd(target, finalCursor));
        assertThat(jdbc.queryForObject("select last_feed_id from eaio_mdm.md_distribution_cursor where target_code = ?",
                Long.class, target)).isEqualTo(finalCursor);
        distributionApi.ack(new MdChangeFeedAckCmd(target, finalCursor - 1));
        assertThat(jdbc.queryForObject("select last_feed_id from eaio_mdm.md_distribution_cursor where target_code = ?",
                Long.class, target)).isEqualTo(finalCursor);

        MdChangeFeedPageDTO resumed = distributionApi.pull(new MdChangeFeedQuery(target, null, 200));
        assertThat(resumed.items()).isEmpty();
        assertThat(resumed.nextCursorId()).isEqualTo(finalCursor);
        assertThat(resumed.hasMore()).isFalse();
    }

    @Test
    @DisplayName("ack 拒绝非法 target、负游标与超过最大 feed id 的游标")
    void ackGuards() {
        String suffix = Long.toString(System.nanoTime());
        String target = "it-guard-" + suffix;
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        long max = jdbc.queryForObject("select coalesce(max(id), 0) from eaio_mdm.md_change_feed", Long.class);
        assertInvalid(() -> distributionApi.ack(new MdChangeFeedAckCmd(target, max + 1)), 25081);
        assertInvalid(() -> distributionApi.ack(new MdChangeFeedAckCmd(target, -1L)), 25081);
        assertInvalid(() -> distributionApi.ack(new MdChangeFeedAckCmd(" ", 0L)), 25082);
        assertInvalid(() -> distributionApi.ack(new MdChangeFeedAckCmd("bad target", 0L)), 25082);
        assertInvalid(() -> distributionApi.pull(new MdChangeFeedQuery("bad target", 0L, 10)), 25082);
        assertInvalid(() -> distributionApi.pull(new MdChangeFeedQuery(target, 0L, 501)), 10000);
    }

    @Test
    @DisplayName("清理只删除超过保留天数的 feed 行，保留新行")
    void cleanupRemovesOnlyExpiredFeedRows() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        long expiredId = 7_100_000_000_000_000L + Math.abs(System.nanoTime() % 1_000_000_000L);
        long freshId = expiredId + 1;
        jdbc.update("insert into eaio_mdm.md_change_feed(id, event_id, type_code, operation, payload_json,"
                + " occurred_at, created_at) values (?, ?, 'material', 'UPDATE', '{}'::jsonb, now() - interval '91 days',"
                + " now() - interval '91 days')", expiredId, "it-expired-" + expiredId);
        jdbc.update("insert into eaio_mdm.md_change_feed(id, event_id, type_code, operation, payload_json,"
                + " occurred_at, created_at) values (?, ?, 'material', 'UPDATE', '{}'::jsonb, now(), now())",
                freshId, "it-fresh-" + freshId);

        feedService.cleanupExpired();

        assertThat(jdbc.queryForObject("select count(*) from eaio_mdm.md_change_feed where id = ?",
                Integer.class, expiredId)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from eaio_mdm.md_change_feed where id = ?",
                Integer.class, freshId)).isEqualTo(1);
    }

    private void assertInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, int code) {
        assertThatThrownBy(action).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getCode()).isEqualTo(code));
    }

    private <T> T withTenant(Long orgId, java.util.function.Supplier<T> action) {
        TenantContextHolder.set(new TenantContext(1L, "admin", orgId, "/", true, "it", 0));
        try {
            return action.get();
        } finally {
            TenantContextHolder.clear();
        }
    }
}
