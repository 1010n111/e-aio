package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class PortalMigrationIT extends IntegrationTestBase {

    private static final List<String> PORTAL_TABLES = List.of("quick_entry", "preference", "message",
            "message_recipient", "notify_task", "event_consume_record");

    @Autowired
    private DataSource dataSource;

    @Test
    @DisplayName("V1 迁移在空库建立 eaio_portal 的 6 张表与关键索引")
    void v1CreatesSixTables() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        List<String> tables = jdbc.queryForList(
                "select table_name from information_schema.tables where table_schema = 'eaio_portal'"
                        + " and table_name <> 'flyway_schema_history'", String.class);
        assertThat(tables).containsExactlyInAnyOrderElementsOf(PORTAL_TABLES);

        List<String> indexes = jdbc.queryForList(
                "select indexname from pg_indexes where schemaname = 'eaio_portal'", String.class);
        assertThat(indexes).contains("uk_quick_entry_user_route", "uk_preference_user_key",
                "uk_message_idempotency", "uk_message_recipient_msg_user",
                "uk_notify_task_idempotency", "idx_notify_task_status_retry",
                "uk_event_consume_record_dedupe");
    }
}
