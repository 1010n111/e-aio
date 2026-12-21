package com.eaio.audit.application;

import com.eaio.audit.config.AuditProperties;
import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditPartitionMaintainer {
    private static final Logger log = LoggerFactory.getLogger(AuditPartitionMaintainer.class);
    private static final DateTimeFormatter SUFFIX = DateTimeFormatter.ofPattern("yyyyMM");
    private final JdbcTemplate jdbc;
    private final AuditProperties props;

    public AuditPartitionMaintainer(JdbcTemplate jdbc, AuditProperties props) {
        this.jdbc = jdbc;
        this.props = props;
    }

    @Scheduled(cron = "${eaio.audit.partition-cron:0 10 1 * * *}")
    public void maintain() {
        try {
            doMaintain();
        } catch (RuntimeException ex) {
            log.warn("审计分区维护失败，行继续落默认分区", ex);
        }
    }

    @Transactional
    protected void doMaintain() {
        YearMonth now = YearMonth.now(ZoneOffset.UTC);
        int ahead = Math.max(0, props.getRetention().getPartitionAheadMonths());
        for (int i = 0; i <= ahead; i++) {
            ensure(now.plusMonths(i));
        }
        List<Date> defaultMonths = jdbc.queryForList(
                "SELECT DISTINCT date_trunc('month', occurred_at)::date FROM eaio_audit.audit_event_p_default",
                Date.class);
        for (Date d : defaultMonths) {
            LocalDate month = d.toLocalDate().withDayOfMonth(1);
            ensure(YearMonth.from(month));
            String part = "eaio_audit.audit_event_p" + SUFFIX.format(month);
            java.sql.Timestamp from = java.sql.Timestamp.from(month.atStartOfDay().toInstant(ZoneOffset.UTC));
            java.sql.Timestamp to = java.sql.Timestamp.from(month.plusMonths(1).atStartOfDay().toInstant(ZoneOffset.UTC));
            jdbc.update("INSERT INTO " + part + " SELECT * FROM eaio_audit.audit_event_p_default "
                    + "WHERE occurred_at >= ? AND occurred_at < ?", from, to);
            jdbc.update("DELETE FROM eaio_audit.audit_event_p_default WHERE occurred_at >= ? AND occurred_at < ?",
                    from, to);
        }
        Long left = jdbc.queryForObject("SELECT count(*) FROM eaio_audit.audit_event_p_default", Long.class);
        long remaining = left == null ? 0L : left;
        AlertMetrics.setDefaultPartitionRows(remaining);
        if (remaining > 0) {
            log.warn("审计默认分区仍有 {} 行（时钟异常或未覆盖月份）", remaining);
        }
    }

    private void ensure(YearMonth month) {
        java.sql.Date day = Date.valueOf(month.atDay(1));
        jdbc.queryForObject("SELECT eaio_audit.create_month_partition(CAST(? AS date))", String.class, day);
    }
}
