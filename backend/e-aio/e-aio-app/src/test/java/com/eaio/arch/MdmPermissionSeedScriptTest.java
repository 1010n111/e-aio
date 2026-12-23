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

class MdmPermissionSeedScriptTest {

    private static final String SCRIPT = "db/migration/iam/V17__seed_mdm_permissions.sql";

    private static final Pattern ROW = Pattern.compile(
            "\\(\\d+, '(mdm:[a-zA-Z:]+)', '[^']+', '(MENU|BUTTON|API)'");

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

    private static final List<String> BUSINESS_USER_CODES = List.of(
            "mdm:type:list", "mdm:type:view", "mdm:attribute:list", "mdm:category:list", "mdm:code:view",
            "mdm:instance:list", "mdm:instance:view", "mdm:instance:add", "mdm:instance:up",
            "mdm:instance:del", "mdm:instance:submit", "mdm:instance:disable", "mdm:instance:enable",
            "mdm:instance:archive", "mdm:instance:merge", "mdm:dedup:detect", "mdm:quality:report",
            "mdm:change:list", "mdm:change:view", "mdm:change:withdraw");

    @Test
    @DisplayName("MDM 权限种子脚本存在且覆盖设计册 7.3 的 31 个权限点")
    void scriptCoversAllMdmPermissions() throws IOException {
        ClassPathResource resource = new ClassPathResource(SCRIPT);
        assertThat(resource.exists()).as(SCRIPT).isTrue();

        Map<String, String> actual = new LinkedHashMap<>();
        Matcher matcher = ROW.matcher(read(resource));
        while (matcher.find()) {
            actual.put(matcher.group(1), matcher.group(2));
        }

        assertThat(actual).containsExactlyInAnyOrderEntriesOf(EXPECTED_TYPES);
        assertThat(actual).hasSize(31);
    }

    @Test
    @DisplayName("MDM 权限种子只建 3 个业务菜单，质量报告与分发拉取不是菜单")
    void exactlyThreeBusinessMenus() throws IOException {
        String script = read(new ClassPathResource(SCRIPT));

        assertThat(script).contains("'/mdm/type'", "'/mdm/instance'", "'/mdm/change'");
        assertThat(EXPECTED_TYPES.entrySet().stream().filter(entry -> "MENU".equals(entry.getValue())))
                .extracting(Map.Entry::getKey)
                .containsExactlyInAnyOrder("mdm:type:list", "mdm:instance:list", "mdm:change:list");
    }

    @Test
    @DisplayName("四个初始角色都有 MDM 授权，BUSINESS_USER 只拿到业务权限集")
    void grantsCoverFourInitialRoles() throws IOException {
        String script = read(new ClassPathResource(SCRIPT));

        assertThat(script).contains("1101, p.id", "1102, p.id", "1103, p.id", "1105, p.id");
        assertThat(occurrences(script, "WHERE p.module = 'mdm' AND p.deleted = false")).isEqualTo(3);

        for (String code : EXPECTED_TYPES.keySet()) {
            int expected = BUSINESS_USER_CODES.contains(code) ? 2 : 1;
            assertThat(occurrences(script, "'" + code + "'")).as(code).isEqualTo(expected);
        }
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

    private static String read(ClassPathResource resource) throws IOException {
        try (var in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
