package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class PortalPermissionSeedIT extends IntegrationTestBase {

    private static final String SCRIPT = "db/migration/iam/V19__seed_portal_permissions.sql";
    private static final String DIRECTORY_CODE = "portal:dir";

    private static final Map<String, String> EXPECTED_TYPES = new LinkedHashMap<>();

    static {
        EXPECTED_TYPES.put("portal:message:list", "MENU");
        EXPECTED_TYPES.put("portal:message:receipt", "API");
        EXPECTED_TYPES.put("portal:notify:list", "MENU");
        EXPECTED_TYPES.put("portal:notify:send", "BUTTON");
        EXPECTED_TYPES.put("portal:notify:retry", "BUTTON");
        EXPECTED_TYPES.put("portal:quickEntry:manage", "BUTTON");
        EXPECTED_TYPES.put("portal:profile:edit", "BUTTON");
    }

    private static final Map<String, String> EXPECTED_ROUTES = Map.of(
            "portal:message:list", "/portal/message",
            "portal:notify:list", "/portal/notify");

    private static final List<String> BUSINESS_USER_CODES = List.of(
            "portal:message:list", "portal:quickEntry:manage");

    @Autowired
    private DataSource dataSource;

    @Test
    @DisplayName("V19 空库迁移落库 7 个 portal 权限点与门户目录，类型/路由/父子层级正确")
    void portalPermissionsSeeded() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select id, code, name, perm_type, parent_id, route_path, module, status, deleted"
                        + " from eaio_iam.permission where module = 'portal'");
        assertThat(rows).hasSize(8);

        Map<Long, String> idToCode = new LinkedHashMap<>();
        Map<String, Map<String, Object>> byCode = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            assertThat(row.get("status")).isEqualTo("ENABLED");
            assertThat(row.get("deleted")).isEqualTo(false);
            assertThat(row.get("module")).isEqualTo("portal");
            Long id = ((Number) row.get("id")).longValue();
            idToCode.put(id, String.valueOf(row.get("code")));
            byCode.put(String.valueOf(row.get("code")), row);
        }

        for (Map.Entry<String, String> expected : EXPECTED_TYPES.entrySet()) {
            Map<String, Object> row = byCode.get(expected.getKey());
            assertThat(row).as("权限点 %s 必须落库", expected.getKey()).isNotNull();
            assertThat(row.get("perm_type")).isEqualTo(expected.getValue());
        }

        Map<String, Object> directory = byCode.get(DIRECTORY_CODE);
        assertThat(directory).isNotNull();
        assertThat(directory.get("name")).isEqualTo("门户");
        assertThat(directory.get("perm_type")).isEqualTo("MENU");
        assertThat(directory.get("parent_id")).isNull();
        assertThat(directory.get("route_path")).isNull();

        for (Map.Entry<String, String> route : EXPECTED_ROUTES.entrySet()) {
            assertThat(byCode.get(route.getKey()).get("route_path")).isEqualTo(route.getValue());
        }

        assertThat(parentCode(byCode, idToCode, "portal:message:list")).isEqualTo(DIRECTORY_CODE);
        assertThat(parentCode(byCode, idToCode, "portal:notify:list")).isEqualTo(DIRECTORY_CODE);
        assertThat(parentCode(byCode, idToCode, "portal:message:receipt"))
                .isEqualTo("portal:message:list");
        assertThat(parentCode(byCode, idToCode, "portal:notify:send")).isEqualTo("portal:notify:list");
        assertThat(parentCode(byCode, idToCode, "portal:notify:retry")).isEqualTo("portal:notify:list");
        assertThat(parentCode(byCode, idToCode, "portal:quickEntry:manage")).isEqualTo(DIRECTORY_CODE);
        assertThat(parentCode(byCode, idToCode, "portal:profile:edit")).isEqualTo(DIRECTORY_CODE);
    }

    @Test
    @DisplayName("初始角色授予：三个管理员角色拥有全部 portal 节点，BUSINESS_USER 仅最小集合")
    void initialRolesGranted() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        List<String> allPortalCodes = new ArrayList<>(EXPECTED_TYPES.keySet());
        allPortalCodes.add(DIRECTORY_CODE);
        for (long roleId : List.of(1101L, 1102L, 1103L)) {
            assertThat(portalCodesForRole(jdbc, roleId))
                    .as("角色 %d 应拥有全部 8 个 portal 节点", roleId)
                    .containsExactlyInAnyOrderElementsOf(allPortalCodes);
        }
        assertThat(portalCodesForRole(jdbc, 1105L))
                .containsExactlyInAnyOrderElementsOf(BUSINESS_USER_CODES);
    }

    @Test
    @DisplayName("重复执行 V19 种子脚本幂等：权限与授权行数不变、无重复码")
    void seedScriptIsIdempotent() throws IOException {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        int permissionBefore = jdbc.queryForObject(
                "select count(*) from eaio_iam.permission where module = 'portal'", Integer.class);
        int grantsBefore = jdbc.queryForObject(
                "select count(*) from eaio_iam.role_permission rp"
                        + " join eaio_iam.permission p on p.id = rp.permission_id where p.module = 'portal'",
                Integer.class);

        jdbc.execute(readScript());

        assertThat(jdbc.queryForObject(
                "select count(*) from eaio_iam.permission where module = 'portal'", Integer.class))
                .isEqualTo(permissionBefore);
        assertThat(jdbc.queryForObject(
                "select count(*) from eaio_iam.role_permission rp"
                        + " join eaio_iam.permission p on p.id = rp.permission_id where p.module = 'portal'",
                Integer.class)).isEqualTo(grantsBefore);
        assertThat(jdbc.queryForObject(
                "select count(*) from (select code from eaio_iam.permission where module = 'portal'"
                        + " group by code having count(*) > 1) duplicates", Integer.class)).isZero();
    }

    private static String parentCode(Map<String, Map<String, Object>> byCode,
                                     Map<Long, String> idToCode, String code) {
        Object parentId = byCode.get(code).get("parent_id");
        if (parentId == null) {
            return null;
        }
        return idToCode.get(((Number) parentId).longValue());
    }

    private List<String> portalCodesForRole(JdbcTemplate jdbc, long roleId) {
        return jdbc.queryForList(
                "select p.code from eaio_iam.role_permission rp"
                        + " join eaio_iam.permission p on p.id = rp.permission_id"
                        + " where rp.role_id = ? and rp.effect = 'GRANT' and rp.deleted = false"
                        + " and p.deleted = false and p.module = 'portal' order by p.code",
                String.class, roleId);
    }

    private static String readScript() throws IOException {
        ClassPathResource resource = new ClassPathResource(SCRIPT);
        try (var in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
