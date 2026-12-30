package com.eaio.arch;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class PortalPermissionSeedScriptTest {

    private static final String SCRIPT = "db/migration/iam/V19__seed_portal_permissions.sql";
    private static final String DIRECTORY_CODE = "portal:dir";

    private static final Pattern ROW = Pattern.compile(
            "\\((\\d+), '(portal:[^']+)', '([^']+)', '(MENU|BUTTON|API|DATA)', "
                    + "(NULL|\\d+), 'portal', (?:NULL|'[^']*'), (NULL|'[^']*'), (?:NULL|'[^']*'), "
                    + "(\\d+), 'ENABLED'");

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

    private static final Map<String, String> EXPECTED_PARENTS = new LinkedHashMap<>();

    static {
        EXPECTED_PARENTS.put("portal:message:list", DIRECTORY_CODE);
        EXPECTED_PARENTS.put("portal:notify:list", DIRECTORY_CODE);
        EXPECTED_PARENTS.put("portal:message:receipt", "portal:message:list");
        EXPECTED_PARENTS.put("portal:notify:send", "portal:notify:list");
        EXPECTED_PARENTS.put("portal:notify:retry", "portal:notify:list");
        EXPECTED_PARENTS.put("portal:quickEntry:manage", DIRECTORY_CODE);
        EXPECTED_PARENTS.put("portal:profile:edit", DIRECTORY_CODE);
    }

    private static final Map<String, String> EXPECTED_ROUTES = Map.of(
            "portal:message:list", "/portal/message",
            "portal:notify:list", "/portal/notify");

    private static final List<String> BUSINESS_USER_CODES = List.of(
            "portal:message:list", "portal:quickEntry:manage");

    @Test
    @DisplayName("V19 种子脚本存在：7 个权限码与 P1-9 7.2 逐字一致，另建门户目录节点")
    void scriptCoversSevenPermissionsAndDirectory() throws IOException {
        ClassPathResource resource = new ClassPathResource(SCRIPT);
        assertThat(resource.exists()).as(SCRIPT).isTrue();

        Map<String, Row> rows = parseRows(read(resource));

        assertThat(rows).hasSize(8);
        Map<String, String> authorityTypes = new LinkedHashMap<>();
        rows.forEach((code, row) -> {
            if (!DIRECTORY_CODE.equals(code)) {
                authorityTypes.put(code, row.type());
            }
        });
        assertThat(authorityTypes).containsExactlyInAnyOrderEntriesOf(EXPECTED_TYPES);
        assertThat(authorityTypes).hasSize(7);

        Row directory = rows.get(DIRECTORY_CODE);
        assertThat(directory).as("门户目录节点必须存在").isNotNull();
        assertThat(directory.name()).isEqualTo("门户");
        assertThat(directory.type()).isEqualTo("MENU");
        assertThat(directory.parentId()).isNull();
        assertThat(directory.route()).isNull();
    }

    @Test
    @DisplayName("门户目录下挂两个页面 MENU，其余为 BUTTON/API 子节点，路由与父子层级正确")
    void menuHierarchyRoutesAndParents() throws IOException {
        String script = read(new ClassPathResource(SCRIPT));
        Map<String, Row> rows = parseRows(script);

        for (Map.Entry<String, String> expected : EXPECTED_TYPES.entrySet()) {
            Row row = rows.get(expected.getKey());
            assertThat(row).as("权限点 %s 必须存在", expected.getKey()).isNotNull();
            assertThat(row.type()).isEqualTo(expected.getValue());
            assertThat(row.parentCode(rows)).as("%s 的父节点", expected.getKey())
                    .isEqualTo(EXPECTED_PARENTS.get(expected.getKey()));
        }

        for (Map.Entry<String, String> route : EXPECTED_ROUTES.entrySet()) {
            assertThat(rows.get(route.getKey()).route()).isEqualTo(route.getValue());
        }
        assertThat(rows.get("portal:message:receipt").route()).isNull();
        assertThat(rows.get("portal:notify:send").route()).isNull();
        assertThat(rows.get("portal:notify:retry").route()).isNull();
        assertThat(rows.get("portal:quickEntry:manage").route()).isNull();
        assertThat(rows.get("portal:profile:edit").route()).isNull();

        assertThat(script).doesNotContain("'/portal/workbench'");
        assertThat(script).doesNotContain("'/portal/profile'");
    }

    @Test
    @DisplayName("管理员三角色按模块全量授权，BUSINESS_USER 仅最小可用集合，脚本幂等可重复执行")
    void roleGrantsFollowV17V18() throws IOException {
        String script = read(new ClassPathResource(SCRIPT));

        assertThat(script).contains("1101, p.id", "1102, p.id", "1103, p.id", "1105, p.id");
        assertThat(occurrences(script, "WHERE p.module = 'portal' AND p.deleted = false"))
                .as("1101/1102/1103 三个管理员角色各一条模块全量授权")
                .isEqualTo(3);
        assertThat(script).contains("8400 + row_number()", "8500 + row_number()",
                "8600 + row_number()", "8700 + row_number()");

        String businessGrant = blockAfter(script, "8700 + row_number()");
        for (String code : BUSINESS_USER_CODES) {
            assertThat(businessGrant).contains("'" + code + "'");
        }
        for (String code : EXPECTED_TYPES.keySet()) {
            if (!BUSINESS_USER_CODES.contains(code)) {
                assertThat(businessGrant).as("BUSINESS_USER 最小集合不得包含 %s", code)
                        .doesNotContain("'" + code + "'");
            }
        }

        for (String code : EXPECTED_TYPES.keySet()) {
            int expectedOccurrences = BUSINESS_USER_CODES.contains(code) ? 2 : 1;
            assertThat(occurrences(script, "'" + code + "'")).as(code)
                    .isEqualTo(expectedOccurrences);
        }
        assertThat(occurrences(script, "ON CONFLICT DO NOTHING")).isEqualTo(5);
    }

    private static Map<String, Row> parseRows(String script) {
        Map<String, Row> rows = new LinkedHashMap<>();
        Matcher matcher = ROW.matcher(script);
        while (matcher.find()) {
            Long parentId = "NULL".equals(matcher.group(5)) ? null : Long.valueOf(matcher.group(5));
            String route = "NULL".equals(matcher.group(6)) ? null : unquote(matcher.group(6));
            Row row = new Row(Long.parseLong(matcher.group(1)), matcher.group(2), matcher.group(3),
                    matcher.group(4), parentId, route, Integer.parseInt(matcher.group(7)));
            rows.put(row.code(), row);
        }
        return rows;
    }

    private static String unquote(String literal) {
        return literal.substring(1, literal.length() - 1);
    }

    private static int occurrences(String text, String token) {
        int count = 0;
        int index = text.indexOf(token);
        while (index >= 0) {
            count++;
            index = text.indexOf(token, index + token.length());
        }
        return count;
    }

    private static String blockAfter(String script, String marker) {
        int start = script.indexOf(marker);
        assertThat(start).as("授权块标记 %s 必须存在", marker).isPositive();
        int end = script.indexOf(';', start);
        return script.substring(start, end < 0 ? script.length() : end);
    }

    private static String read(ClassPathResource resource) throws IOException {
        try (var in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private record Row(long id, String code, String name, String type, Long parentId,
                        String route, int sortOrder) {

        private String parentCode(Map<String, Row> rows) {
            if (parentId == null) {
                return null;
            }
            return rows.values().stream()
                    .filter(row -> row.id == parentId)
                    .map(Row::code)
                    .findFirst()
                    .orElseThrow();
        }
    }
}
