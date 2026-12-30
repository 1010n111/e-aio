package com.eaio.it;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;

final class OaItSupport {

    private static final long DEFAULT_ADMIN_ID = 1L;

    private OaItSupport() {
    }

    static long ensureAdmin(JdbcTemplate jdbc) {
        List<Long> existing = jdbc.queryForList(
                "select id from eaio_iam.sys_user where super_admin = true and deleted = false order by id limit 1",
                Long.class);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        jdbc.update("INSERT INTO eaio_iam.sys_user (id, username, nickname, status, user_type, source, "
                + "super_admin, created_at, version, deleted) VALUES (?, ?, ?, 'ACTIVE', 'PERSON', 'LOCAL', "
                + "true, now(), 0, false) ON CONFLICT (id) DO UPDATE SET super_admin = true, deleted = false, "
                + "status = 'ACTIVE'", DEFAULT_ADMIN_ID, "oa-it-admin", "OA IT Admin");
        return jdbc.queryForObject(
                "select id from eaio_iam.sys_user where super_admin = true and deleted = false order by id limit 1",
                Long.class);
    }
}
