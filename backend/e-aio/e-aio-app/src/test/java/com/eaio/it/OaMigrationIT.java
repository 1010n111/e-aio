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
class OaMigrationIT extends IntegrationTestBase {

    private static final List<String> OA_TABLES = List.of("todo", "schedule", "schedule_participant",
            "meeting_room", "meeting_booking", "meeting_minutes", "doc", "doc_version", "doc_permission",
            "kb", "kb_category", "kb_article", "chat_conversation", "chat_member", "chat_message",
            "event_outbox", "event_consume_record");

    @Autowired
    private DataSource dataSource;

    @Test
    @DisplayName("V1 迁移在空库建立 eaio_oa 的 17 张表与关键索引")
    void v1CreatesSeventeenTables() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        List<String> tables = jdbc.queryForList(
                "select table_name from information_schema.tables where table_schema = 'eaio_oa'"
                        + " and table_name <> 'flyway_schema_history'",
                String.class);
        assertThat(tables).containsAll(OA_TABLES).hasSize(17);

        List<String> indexes = jdbc.queryForList(
                "select indexname from pg_indexes where schemaname = 'eaio_oa'", String.class);
        assertThat(indexes).contains("uk_todo_source_user", "uk_doc_owner_name", "uk_doc_permission_subject",
                "idx_meeting_booking_attendees", "uk_chat_conversation_single_key",
                "uk_event_outbox_event", "uk_event_consume_record_dedupe");

        Integer auditColumns = jdbc.queryForObject(
                "select count(*) from information_schema.columns where table_schema = 'eaio_oa'"
                        + " and column_name = 'created_by' and table_name in"
                        + " ('schedule_participant', 'doc_permission', 'chat_member')",
                Integer.class);
        assertThat(auditColumns).isEqualTo(3);
    }

    @Test
    @DisplayName("V18 种子落库 38 个 oa 权限点、6 个页面菜单与公告入口")
    void v18SeedsOaPermissions() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        List<String> codes = jdbc.queryForList(
                "select code from eaio_iam.permission where module = 'oa' and deleted = false", String.class);
        assertThat(codes).hasSize(38);
        List<String> routes = jdbc.queryForList(
                "select route_path from eaio_iam.permission where module = 'oa' and perm_type = 'MENU'"
                        + " and route_path is not null and deleted = false", String.class);
        assertThat(routes).containsExactlyInAnyOrder("/oa/todo", "/oa/schedule", "/oa/meeting", "/oa/doc",
                "/oa/kb", "/oa/message");
        Integer notice = jdbc.queryForObject(
                "select count(*) from eaio_iam.permission where code = 'platform:notice:list' and deleted = false",
                Integer.class);
        assertThat(notice).isEqualTo(1);
    }
}
