package com.eaio.arch;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PortalPermissionCodeContractTest {

    private static final String SPEC_FILE = "docs/04-企业级一体化管理系统-e-aio-详细设计说明书-P1-9-portal.md";
    private static final String SEED_FILE =
            "backend/e-aio/e-aio-iam/src/main/resources/db/migration/iam/V19__seed_portal_permissions.sql";
    private static final String BACKEND_DIR = "backend/e-aio/e-aio-portal/src/main/java";
    private static final String FRONTEND_DIR = "frontend/src";

    private static final Set<String> ALL_CODES = Set.of(
            "portal:message:list", "portal:message:receipt", "portal:notify:list",
            "portal:notify:retry", "portal:notify:send", "portal:profile:edit",
            "portal:quickEntry:manage");
    private static final String RESERVED_CODE = "portal:profile:edit";
    private static final Set<String> ACTIVE_CODES = Set.of(
            "portal:message:list", "portal:message:receipt", "portal:notify:list",
            "portal:notify:retry", "portal:notify:send", "portal:quickEntry:manage");

    private static final Pattern CODE = Pattern.compile("portal:[a-zA-Z][a-zA-Z0-9]*:[a-zA-Z][a-zA-Z0-9]*");
    private static final Pattern AUTHORITY = Pattern.compile("hasAuthority\\('([^']+)'\\)");
    private static final List<String> PORTAL_ROUTES = List.of(
            "/portal/workbench", "/portal/message", "/portal/notify", "/portal/profile");

    @Test
    @DisplayName("portal 7 个权限点：设计册 7.2、V19 种子逐字一致；6 个启用码与后端 @PreAuthorize/前端调用串一致")
    void portalPermissionSetsMatch() {
        Path root = repoRoot();
        String spec = read(root.resolve(SPEC_FILE));
        String specSection = spec.split("### 7\\.2", 2)[1].split("### 7\\.3", 2)[0];

        Set<String> specCodes = find(CODE, specSection);
        Set<String> seedCodes = find(CODE, read(root.resolve(SEED_FILE)));
        Set<String> backendCodes = sourceCodes(root.resolve(BACKEND_DIR), AUTHORITY);
        Set<String> frontendCodes = sourceCodes(root.resolve(FRONTEND_DIR), CODE);

        assertThat(specCodes).as("P1-9 设计册 7.2 权限点").containsExactlyInAnyOrderElementsOf(ALL_CODES);
        assertThat(seedCodes).as("V19 种子权限点").containsExactlyInAnyOrderElementsOf(ALL_CODES);
        assertThat(backendCodes).as("portal 后端 @PreAuthorize 与启用权限点一致")
                .containsExactlyInAnyOrderElementsOf(ACTIVE_CODES);
        assertThat(frontendCodes).as("前端调用串与启用权限点一致")
                .containsExactlyInAnyOrderElementsOf(ACTIVE_CODES);
        assertThat(specCodes).contains(RESERVED_CODE);
        assertThat(seedCodes).contains(RESERVED_CODE);
    }

    @Test
    @DisplayName("portal 4 个前端页面路由与兜底菜单入口完整")
    void portalRoutesAndFallbackMenusAreComplete() {
        Path root = repoRoot();
        String router = read(root.resolve("frontend/src/router/index.js"));
        String layout = read(root.resolve("frontend/src/layout/AppLayout.vue"))
                + read(root.resolve("frontend/src/layout/menu.js"));
        for (String route : PORTAL_ROUTES) {
            assertThat(router).as("路由缺失: " + route).contains("path: '" + route.substring(1) + "'");
            assertThat(layout).as("兜底菜单缺失: " + route).contains("path: '" + route + "'");
        }
    }

    private static Set<String> sourceCodes(Path directory, Pattern pattern) {
        Set<String> codes = new HashSet<>();
        try (Stream<Path> files = Files.walk(directory)) {
            files.filter(Files::isRegularFile)
                    .filter(PortalPermissionCodeContractTest::isSource)
                    .forEach(path -> codes.addAll(find(pattern, read(path))));
        } catch (IOException e) {
            throw new IllegalStateException("读取权限点源码失败：" + directory, e);
        }
        return codes;
    }

    private static boolean isSource(Path path) {
        String name = path.getFileName().toString();
        return (name.endsWith(".java") || name.endsWith(".js") || name.endsWith(".vue")
                || name.endsWith(".ts") || name.endsWith(".tsx")) && !name.contains(".test.");
    }

    private static Set<String> find(Pattern pattern, String content) {
        Set<String> values = new HashSet<>();
        Matcher matcher = pattern.matcher(content);
        while (matcher.find()) {
            values.add(matcher.groupCount() == 0 ? matcher.group() : matcher.group(1));
        }
        return values;
    }

    private static String read(Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("读取文件失败：" + path, e);
        }
    }

    private static Path repoRoot() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            if (Files.isRegularFile(current.resolve(SPEC_FILE)) && Files.isDirectory(current.resolve(FRONTEND_DIR))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("找不到 e-aio 仓库根目录");
    }
}
