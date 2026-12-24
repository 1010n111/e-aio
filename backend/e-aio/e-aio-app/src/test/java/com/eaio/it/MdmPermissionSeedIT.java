package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.sql.DataSource;

import com.eaio.iam.api.PermissionApi;
import com.eaio.iam.api.dto.MenuNodeDTO;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MdmPermissionSeedIT extends IntegrationTestBase {

    private static final String SCRIPT = "db/migration/iam/V17__seed_mdm_permissions.sql";

    private static final Map<String, String> EXPECTED_TYPES = new LinkedHashMap<>();

    static {
        EXPECTED_TYPES.put("mdm:type:list", "MENU");
        EXPECTED_TYPES.put("mdm:type:view", "API");
        EXPECTED_TYPES.put("mdm:type:add", "BUTTON");
        EXPECTED_TYPES.put("mdm:type:up", "BUTTON");
        EXPECTED_TYPES.put("mdm:type:del", "BUTTON");
        EXPECTED_TYPES.put("mdm:attribute:list", "API");
        EXPECTED_TYPES.put("mdm:attribute:add", "BUTTON");
        EXPECTED_TYPES.put("mdm:attribute:up", "BUTTON");
        EXPECTED_TYPES.put("mdm:attribute:del", "BUTTON");
        EXPECTED_TYPES.put("mdm:category:list", "API");
        EXPECTED_TYPES.put("mdm:category:add", "BUTTON");
        EXPECTED_TYPES.put("mdm:category:up", "BUTTON");
        EXPECTED_TYPES.put("mdm:category:del", "BUTTON");
        EXPECTED_TYPES.put("mdm:code:view", "API");
        EXPECTED_TYPES.put("mdm:code:save", "BUTTON");
        EXPECTED_TYPES.put("mdm:instance:list", "MENU");
        EXPECTED_TYPES.put("mdm:instance:view", "API");
        EXPECTED_TYPES.put("mdm:instance:add", "BUTTON");
        EXPECTED_TYPES.put("mdm:instance:up", "BUTTON");
        EXPECTED_TYPES.put("mdm:instance:del", "BUTTON");
        EXPECTED_TYPES.put("mdm:instance:submit", "BUTTON");
        EXPECTED_TYPES.put("mdm:instance:disable", "BUTTON");
        EXPECTED_TYPES.put("mdm:instance:enable", "BUTTON");
        EXPECTED_TYPES.put("mdm:instance:archive", "BUTTON");
        EXPECTED_TYPES.put("mdm:instance:merge", "BUTTON");
        EXPECTED_TYPES.put("mdm:change:list", "MENU");
        EXPECTED_TYPES.put("mdm:change:view", "API");
        EXPECTED_TYPES.put("mdm:change:withdraw", "BUTTON");
        EXPECTED_TYPES.put("mdm:dedup:detect", "BUTTON");
        EXPECTED_TYPES.put("mdm:quality:report", "BUTTON");
        EXPECTED_TYPES.put("mdm:feed:pull", "API");
    }

    private static final Map<String, String> EXPECTED_MENU_ROUTES = Map.of(
            "mdm:type:list", "/mdm/type",
            "mdm:instance:list", "/mdm/instance",
            "mdm:change:list", "/mdm/change");

    private static final List<String> BUSINESS_USER_CODES = List.of(
            "mdm:type:list", "mdm:type:view", "mdm:attribute:list", "mdm:category:list", "mdm:code:view",
            "mdm:instance:list", "mdm:instance:view", "mdm:instance:add", "mdm:instance:up",
            "mdm:instance:del", "mdm:instance:submit", "mdm:instance:disable", "mdm:instance:enable",
            "mdm:instance:archive", "mdm:instance:merge", "mdm:dedup:detect", "mdm:quality:report",
            "mdm:change:list", "mdm:change:view", "mdm:change:withdraw");

    @Autowired
    private DataSource dataSource;

    @Autowired
    private PermissionApi permissionApi;

    @LocalServerPort
    private int port;

    @Test
    @DisplayName("空库启动后 MDM 的 31 个权限点与 3 个业务菜单落库，类型/路由/状态正确")
    void mdmPermissionsSeeded() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select id, code, name, perm_type, parent_id, route_path, status, deleted"
                        + " from eaio_iam.permission where module = 'mdm'");
        assertThat(rows).hasSize(31);
        Map<String, String> types = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            assertThat(row.get("status")).isEqualTo("ENABLED");
            assertThat(row.get("deleted")).isEqualTo(false);
            types.put(String.valueOf(row.get("code")), String.valueOf(row.get("perm_type")));
        }
        assertThat(types).containsExactlyInAnyOrderEntriesOf(EXPECTED_TYPES);

        List<Map<String, Object>> menus = rows.stream()
                .filter(row -> "MENU".equals(row.get("perm_type")))
                .toList();
        assertThat(menus).hasSize(3);
        Map<String, String> routes = new LinkedHashMap<>();
        for (Map<String, Object> menu : menus) {
            assertThat(menu.get("parent_id")).isNull();
            routes.put(String.valueOf(menu.get("code")), String.valueOf(menu.get("route_path")));
        }
        assertThat(routes).containsExactlyInAnyOrderEntriesOf(EXPECTED_MENU_ROUTES);

        Map<String, Object> quality = rows.stream()
                .filter(row -> "mdm:quality:report".equals(row.get("code")))
                .findFirst()
                .orElseThrow();
        assertThat(quality.get("name")).isEqualTo("基础质量报告");
        assertThat(quality.get("perm_type")).isEqualTo("BUTTON");
        Long instanceMenuId = rows.stream()
                .filter(row -> "mdm:instance:list".equals(row.get("code")))
                .map(row -> ((Number) row.get("id")).longValue())
                .findFirst()
                .orElseThrow();
        assertThat(((Number) quality.get("parent_id")).longValue()).isEqualTo(instanceMenuId);
    }

    @Test
    @DisplayName("初始角色授予：三个管理员角色拥有全部 MDM 权限，业务用户拥有业务权限集")
    void initialRolesGranted() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        for (long roleId : List.of(1101L, 1102L, 1103L)) {
            List<String> codes = mdmCodesForRole(jdbc, roleId);
            assertThat(codes).as("角色 %d 应拥有全部 31 个 MDM 权限", roleId)
                    .containsExactlyInAnyOrderElementsOf(EXPECTED_TYPES.keySet());
        }
        List<String> businessCodes = mdmCodesForRole(jdbc, 1105L);
        assertThat(businessCodes).containsExactlyInAnyOrderElementsOf(BUSINESS_USER_CODES);
        assertThat(businessCodes).doesNotContain(
                "mdm:type:add", "mdm:type:del", "mdm:code:save", "mdm:feed:pull");
    }

    @Test
    @DisplayName("重复执行 MDM 种子脚本幂等：权限与角色授权行数不变、无重复码")
    void seedScriptIsIdempotent() throws IOException {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        int permissionBefore = jdbc.queryForObject(
                "select count(*) from eaio_iam.permission where module = 'mdm'", Integer.class);
        int grantsBefore = jdbc.queryForObject(
                "select count(*) from eaio_iam.role_permission rp"
                        + " join eaio_iam.permission p on p.id = rp.permission_id where p.module = 'mdm'",
                Integer.class);

        jdbc.execute(readScript());

        assertThat(jdbc.queryForObject(
                "select count(*) from eaio_iam.permission where module = 'mdm'", Integer.class))
                .isEqualTo(permissionBefore);
        assertThat(jdbc.queryForObject(
                "select count(*) from eaio_iam.role_permission rp"
                        + " join eaio_iam.permission p on p.id = rp.permission_id where p.module = 'mdm'",
                Integer.class)).isEqualTo(grantsBefore);
        assertThat(jdbc.queryForObject(
                "select count(*) from (select code from eaio_iam.permission where module = 'mdm'"
                        + " group by code having count(*) > 1) duplicates", Integer.class)).isZero();
    }

    @Test
    @DisplayName("IAM 权限管理页接口可按模块查询与按关键字搜索 MDM 权限")
    void adminPageCanQueryMdmPermissions() throws IOException {
        JsonNode page = postJson("/api/iam/permission/GetPage",
                "{\"module\":\"mdm\",\"pageNum\":1,\"pageSize\":50}");
        assertThat(page.path("code").asInt()).isZero();
        assertThat(page.path("data").path("total").asLong()).isEqualTo(31);
        JsonNode records = page.path("data").path("records");
        assertThat(records.size()).isEqualTo(31);
        for (JsonNode record : records) {
            assertThat(record.path("module").asText()).isEqualTo("mdm");
        }

        JsonNode searched = postJson("/api/iam/permission/GetPage",
                "{\"keyword\":\"基础质量\",\"module\":\"mdm\",\"pageNum\":1,\"pageSize\":20}");
        assertThat(searched.path("data").path("total").asLong()).isEqualTo(1);
        assertThat(searched.path("data").path("records").get(0).path("code").asText())
                .isEqualTo("mdm:quality:report");
    }

    @Test
    @DisplayName("IAM 角色管理接口可给角色授予和撤销 MDM 权限")
    void roleCanGrantAndRevokeMdmPermissions() throws IOException {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        long roleId = postJson("/api/iam/role/Add",
                "{\"code\":\"MDM_IT_" + System.nanoTime() + "\",\"name\":\"MDM IT\"}").path("data").asLong();
        assertThat(roleId).isPositive();
        List<Long> permissionIds = jdbc.queryForList(
                "select id from eaio_iam.permission where code in ('mdm:type:list', 'mdm:quality:report')"
                        + " and deleted = false order by id", Long.class);
        assertThat(permissionIds).hasSize(2);

        postJson("/api/iam/role/AssignPermissions",
                "{\"roleId\":" + roleId + ",\"permissionIds\":[" + permissionIds.get(0) + ","
                        + permissionIds.get(1) + "]}");
        assertThat(jdbc.queryForObject(
                "select count(*) from eaio_iam.role_permission where role_id = ? and deleted = false",
                Integer.class, roleId)).isEqualTo(2);

        postJson("/api/iam/role/AssignPermissions", "{\"roleId\":" + roleId + ",\"permissionIds\":[]}");
        assertThat(jdbc.queryForObject(
                "select count(*) from eaio_iam.role_permission where role_id = ? and deleted = false",
                Integer.class, roleId)).isZero();
    }

    @Test
    @DisplayName("无权限用户菜单不显示 MDM，授予 BUSINESS_USER 后显示三个 MDM 菜单")
    void menuVisibilityFollowsGrants() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        long userId = 990001L;
        jdbc.update("insert into eaio_iam.sys_user (id, username, user_type, status, source,"
                + " super_admin, created_at, version, deleted) values (?, ?, 'PERSON', 'ACTIVE', 'LOCAL',"
                + " false, now(), 0, false)", userId, "mdm_it_" + System.nanoTime());
        try {
            assertThat(permissionApi.menuTree(userId))
                    .extracting(MenuNodeDTO::code)
                    .noneMatch(code -> code.startsWith("mdm:"));

            jdbc.update("insert into eaio_iam.user_role (id, user_id, role_id, status, granted_at,"
                    + " created_at, version, deleted) values (?, ?, 1105, 'ACTIVE', now(), now(), 0, false)",
                    userId + 1, userId);

            assertThat(permissionApi.menuTree(userId))
                    .extracting(MenuNodeDTO::code)
                    .contains("mdm:type:list", "mdm:instance:list", "mdm:change:list");
        } finally {
            jdbc.update("delete from eaio_iam.user_role where user_id = ?", userId);
            jdbc.update("delete from eaio_iam.sys_user where id = ?", userId);
        }
    }

    @Test
    @DisplayName("缺少 MDM 权限时后端返回 10403，持有权限时放行")
    void missingMdmPermissionReturns10403() throws IOException {
        try {
            ItSecurityConfig.setLimitedAuthorities(List.of("mdm:type:list"));
            JsonNode denied = postJson("/api/mdm/it-permission/type-add", "{}");
            assertThat(denied.path("code").asInt()).isEqualTo(10403);

            ItSecurityConfig.setLimitedAuthorities(List.of("mdm:type:add"));
            JsonNode allowed = postJson("/api/mdm/it-permission/type-add", "{}");
            assertThat(allowed.path("code").asInt()).isZero();
            assertThat(allowed.path("data").path("ok").asBoolean()).isTrue();
        } finally {
            ItSecurityConfig.setLimitedAuthorities(null);
        }
    }

    private List<String> mdmCodesForRole(JdbcTemplate jdbc, long roleId) {
        return jdbc.queryForList(
                "select p.code from eaio_iam.role_permission rp"
                        + " join eaio_iam.permission p on p.id = rp.permission_id"
                        + " where rp.role_id = ? and rp.effect = 'GRANT' and rp.deleted = false"
                        + " and p.deleted = false and p.module = 'mdm' order by p.code",
                String.class, roleId);
    }

    private JsonNode postJson(String path, String body) throws IOException {
        String response = RestClient.create("http://localhost:" + port)
                .post()
                .uri(path)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
        return new ObjectMapper().readTree(response);
    }

    private static String readScript() throws IOException {
        ClassPathResource resource = new ClassPathResource(SCRIPT);
        try (var in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
