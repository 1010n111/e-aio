package com.eaio.arch;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PermissionCodeContractTest {

    private static final String SPEC_FILE =
            "docs/04-企业级一体化管理系统-e-aio-详细设计说明书-P1-3-platform.md";
    private static final String SPEC_WORKFLOW_FILE =
            "docs/04-企业级一体化管理系统-e-aio-详细设计说明书-P1-6-workflow-approval.md";
    private static final String SPEC_MDM_FILE =
            "docs/04-企业级一体化管理系统-e-aio-详细设计说明书-P1-7-mdm.md";
    private static final String MDM_SEED_FILE =
            "backend/e-aio/e-aio-iam/src/main/resources/db/migration/iam/V17__seed_mdm_permissions.sql";
    private static final Pattern CODE = Pattern.compile("platform:[A-Za-z][A-Za-z0-9]*:[A-Za-z][A-Za-z0-9]*");
    private static final Pattern WORKFLOW_APPROVAL_CODE = Pattern.compile(
            "(?:(?:workflow|approval):(?!timeout:scan|outbox:publish)[A-Za-z][A-Za-z0-9]*:[A-Za-z][A-Za-z0-9]*"
                    + "|approval:submit)(?![A-Za-z0-9_:])");
    private static final Pattern AUTHORITY = Pattern.compile("hasAuthority\\('([^']+)'\\)");
    private static final Pattern MDM_CODE = Pattern.compile("mdm:[A-Za-z][A-Za-z0-9]*:[A-Za-z][A-Za-z0-9]*");
    private static final Pattern MDM_SEED_CODE = Pattern.compile("'(mdm:[a-zA-Z:]+)'");
    private static final Set<String> MDM_IN_PROCESS_ONLY = Set.of("mdm:feed:pull");

    @Test
    @DisplayName("7.3 权限点总表、后端 @PreAuthorize 与前端调用串逐字一致")
    void permissionSetsMatch() {
        Path root = repoRoot();
        Set<String> table = tableCodes(root.resolve(SPEC_FILE), CODE);
        Set<String> backend = sourceCodes(root.resolve("backend/e-aio/e-aio-platform/src/main/java"), AUTHORITY);
        Set<String> frontend = sourceCodes(root.resolve("frontend/src"), CODE);

        assertThat(table).as("7.3 权限点表不得为空").isNotEmpty();
        assertThat(backend).as("后端注解必须覆盖且只覆盖 7.3 权限点")
                .containsExactlyInAnyOrderElementsOf(table);
        assertThat(frontend).as("前端调用串必须覆盖且只覆盖 7.3 权限点")
                .containsExactlyInAnyOrderElementsOf(table);
    }

    @Test
    @DisplayName("P1-6 7.3 权限点总表、workflow/approval 后端与前端调用串逐字一致")
    void workflowApprovalPermissionSetsMatch() {
        Path root = repoRoot();
        Set<String> table = tableCodes(root.resolve(SPEC_WORKFLOW_FILE), WORKFLOW_APPROVAL_CODE);
        Set<String> backend = new HashSet<>();
        backend.addAll(sourceCodes(root.resolve("backend/e-aio/e-aio-workflow/src/main/java"), WORKFLOW_APPROVAL_CODE));
        backend.addAll(sourceCodes(root.resolve("backend/e-aio/e-aio-approval/src/main/java"), WORKFLOW_APPROVAL_CODE));
        Set<String> frontend = sourceCodes(root.resolve("frontend/src"), WORKFLOW_APPROVAL_CODE);

        assertThat(table).as("P1-6 7.3 权限点表不得为空").isNotEmpty();
        assertThat(backend).as("workflow/approval 后端必须覆盖且只覆盖 P1-6 7.3 权限点")
                .containsExactlyInAnyOrderElementsOf(table);
        assertThat(frontend).as("前端调用串必须覆盖且只覆盖 P1-6 7.3 权限点")
                .containsExactlyInAnyOrderElementsOf(table);
    }

    @Test
    @DisplayName("P1-7 7.3 权限点总表、种子脚本、后端 @PreAuthorize 与前端调用串逐字一致")
    void mdmPermissionSetsMatch() {
        Path root = repoRoot();
        Set<String> table = tableCodes(root.resolve(SPEC_MDM_FILE), MDM_CODE);
        Set<String> seed = find(MDM_SEED_CODE, read(root.resolve(MDM_SEED_FILE)));
        Set<String> backend = sourceCodes(root.resolve("backend/e-aio/e-aio-mdm/src/main/java"), AUTHORITY);
        Set<String> frontend = sourceCodes(root.resolve("frontend/src"), MDM_CODE);
        Set<String> rest = new HashSet<>(table);
        rest.removeAll(MDM_IN_PROCESS_ONLY);

        assertThat(table).as("P1-7 7.3 权限点表必须为 31 个").hasSize(31);
        assertThat(seed).as("MDM 权限种子必须覆盖且只覆盖 7.3 权限点")
                .containsExactlyInAnyOrderElementsOf(table);
        assertThat(backend).as("MDM 后端 REST 注解必须覆盖除进程内权限外的 7.3 权限点")
                .containsExactlyInAnyOrderElementsOf(rest);
        assertThat(frontend).as("前端调用串必须覆盖且只覆盖 7.3 权限点")
                .containsExactlyInAnyOrderElementsOf(table);
    }

    private static Set<String> tableCodes(Path spec, Pattern pattern) {
        String content = read(spec);
        int start = content.indexOf("### 7.3");
        int end = content.indexOf("### 7.4", start);
        if (start < 0 || end < 0) {
            throw new IllegalStateException("找不到 7.3 权限点表");
        }
        return find(pattern, content.substring(start, end));
    }

    private static Set<String> sourceCodes(Path directory, Pattern pattern) {
        Set<String> codes = new HashSet<>();
        try (Stream<Path> files = Files.walk(directory)) {
            files.filter(Files::isRegularFile)
                    .filter(PermissionCodeContractTest::isSource)
                    .forEach(path -> codes.addAll(find(pattern, read(path))));
        } catch (IOException e) {
            throw new IllegalStateException("读取权限点源码失败：" + directory, e);
        }
        return codes;
    }

    private static boolean isSource(Path path) {
        String name = path.getFileName().toString();
        return name.endsWith(".java") || name.endsWith(".js") || name.endsWith(".vue")
                || name.endsWith(".ts") || name.endsWith(".tsx");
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
            if (Files.isRegularFile(current.resolve(SPEC_FILE)) && Files.isDirectory(current.resolve("frontend/src"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("找不到 e-aio 仓库根目录");
    }
}
