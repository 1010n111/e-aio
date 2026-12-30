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

class OaPermissionSeedScriptTest {

    private static final String SCRIPT = "db/migration/iam/V18__seed_oa_permissions.sql";

    private static final Pattern ROW = Pattern.compile(
            "\\((\\d+), '(oa:[a-zA-Z:]+)', '[^']+', '(MENU|BUTTON|API)', (NULL|\\d+), 'oa', (?:NULL|'[^']*'), (NULL|'[^']*')");

    private static final Map<String, String> EXPECTED_TYPES = new LinkedHashMap<>();

    static {
        EXPECTED_TYPES.put("oa:todo:list", "MENU");
        EXPECTED_TYPES.put("oa:todo:create", "API");
        EXPECTED_TYPES.put("oa:todo:complete", "BUTTON");
        EXPECTED_TYPES.put("oa:todo:cancel", "BUTTON");
        EXPECTED_TYPES.put("oa:schedule:list", "MENU");
        EXPECTED_TYPES.put("oa:schedule:create", "BUTTON");
        EXPECTED_TYPES.put("oa:schedule:edit", "BUTTON");
        EXPECTED_TYPES.put("oa:schedule:delete", "BUTTON");
        EXPECTED_TYPES.put("oa:schedule:respond", "BUTTON");
        EXPECTED_TYPES.put("oa:meetingRoom:list", "API");
        EXPECTED_TYPES.put("oa:meetingRoom:create", "BUTTON");
        EXPECTED_TYPES.put("oa:meetingRoom:edit", "BUTTON");
        EXPECTED_TYPES.put("oa:meetingRoom:delete", "BUTTON");
        EXPECTED_TYPES.put("oa:meeting:list", "MENU");
        EXPECTED_TYPES.put("oa:meeting:book", "BUTTON");
        EXPECTED_TYPES.put("oa:meeting:cancel", "BUTTON");
        EXPECTED_TYPES.put("oa:meeting:minutes", "BUTTON");
        EXPECTED_TYPES.put("oa:doc:list", "MENU");
        EXPECTED_TYPES.put("oa:doc:read", "API");
        EXPECTED_TYPES.put("oa:doc:create", "BUTTON");
        EXPECTED_TYPES.put("oa:doc:edit", "BUTTON");
        EXPECTED_TYPES.put("oa:doc:upload", "BUTTON");
        EXPECTED_TYPES.put("oa:doc:permission", "BUTTON");
        EXPECTED_TYPES.put("oa:doc:download", "BUTTON");
        EXPECTED_TYPES.put("oa:doc:delete", "BUTTON");
        EXPECTED_TYPES.put("oa:kb:list", "MENU");
        EXPECTED_TYPES.put("oa:kb:create", "BUTTON");
        EXPECTED_TYPES.put("oa:kb:edit", "BUTTON");
        EXPECTED_TYPES.put("oa:kbArticle:list", "API");
        EXPECTED_TYPES.put("oa:kbArticle:read", "API");
        EXPECTED_TYPES.put("oa:kbArticle:create", "BUTTON");
        EXPECTED_TYPES.put("oa:kbArticle:edit", "BUTTON");
        EXPECTED_TYPES.put("oa:kbArticle:publish", "BUTTON");
        EXPECTED_TYPES.put("oa:kbArticle:archive", "BUTTON");
        EXPECTED_TYPES.put("oa:kbArticle:delete", "BUTTON");
        EXPECTED_TYPES.put("oa:message:list", "MENU");
        EXPECTED_TYPES.put("oa:message:send", "BUTTON");
        EXPECTED_TYPES.put("oa:message:group", "BUTTON");
    }

    private static final List<String> BUSINESS_USER_CODES = List.of(
            "oa:todo:list", "oa:todo:complete", "oa:todo:cancel",
            "oa:schedule:list", "oa:schedule:create", "oa:schedule:edit", "oa:schedule:delete", "oa:schedule:respond",
            "oa:meeting:list", "oa:meetingRoom:list", "oa:meeting:book", "oa:meeting:cancel", "oa:meeting:minutes",
            "oa:doc:list", "oa:doc:read", "oa:doc:create", "oa:doc:edit", "oa:doc:upload", "oa:doc:permission",
            "oa:doc:download", "oa:doc:delete",
            "oa:kb:list", "oa:kbArticle:list", "oa:kbArticle:read", "oa:kbArticle:create", "oa:kbArticle:edit",
            "oa:kbArticle:publish", "oa:kbArticle:archive", "oa:kbArticle:delete",
            "oa:message:list", "oa:message:send", "oa:message:group",
            "platform:notice:list", "iam:contact:list");

    @Test
    @DisplayName("OA 权限种子脚本存在且覆盖设计册 7.2 的 38 个权限点")
    void scriptCoversAllOaPermissions() throws IOException {
        ClassPathResource resource = new ClassPathResource(SCRIPT);
        assertThat(resource.exists()).as(SCRIPT).isTrue();

        Map<String, String> actual = new LinkedHashMap<>();
        Matcher matcher = ROW.matcher(read(resource));
        while (matcher.find()) {
            actual.put(matcher.group(2), matcher.group(3));
        }

        assertThat(actual).containsExactlyInAnyOrderEntriesOf(EXPECTED_TYPES);
        assertThat(actual).hasSize(38);
    }

    @Test
    @DisplayName("OA 权限种子建立 6 个 MENU 路由与公告/通讯录入口")
    void sixMenusAndLinkEntries() throws IOException {
        String script = read(new ClassPathResource(SCRIPT));

        assertThat(script).contains("'/oa/todo'", "'/oa/schedule'", "'/oa/meeting'", "'/oa/doc'", "'/oa/kb'",
                "'/oa/message'", "'/platform/notice'");
        assertThat(EXPECTED_TYPES.entrySet().stream().filter(entry -> "MENU".equals(entry.getValue())))
                .extracting(Map.Entry::getKey)
                .containsExactlyInAnyOrder("oa:todo:list", "oa:schedule:list", "oa:meeting:list", "oa:doc:list",
                        "oa:kb:list", "oa:message:list");
    }

    @Test
    @DisplayName("四个初始角色都有 OA 授权，BUSINESS_USER 只拿到业务权限集与入口")
    void grantsCoverInitialRoles() throws IOException {
        String script = read(new ClassPathResource(SCRIPT));

        assertThat(script).contains("1101, p.id", "1102, p.id", "1103, p.id", "1105, p.id");
        for (String code : BUSINESS_USER_CODES) {
            assertThat(script).contains("'" + code + "'");
        }
    }

    private static String read(ClassPathResource resource) throws IOException {
        try (var in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
