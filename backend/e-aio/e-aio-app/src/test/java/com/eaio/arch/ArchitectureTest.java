package com.eaio.arch;

import static org.assertj.core.api.Assertions.assertThat;

import java.beans.Introspector;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.eaio.EaioApplication;
import com.eaio.arch.probes.DuplicatedWithinModuleErrorCode;
import com.eaio.arch.probes.GenericSegmentClashErrorCode;
import com.eaio.arch.probes.OutOfSegmentErrorCode;
import com.eaio.arch.probes.audit.AuditA8OwnerProbe;
import com.eaio.arch.probes.audit.AuditAppendOnlyProbe;
import com.eaio.arch.probes.events.BadEventProbe;
import com.eaio.arch.probes.events.MissingOccurredAtProbe;
import com.eaio.arch.probes.internal.InternalProbe;
import com.eaio.arch.probes.owner.OwnerProbe;
import com.eaio.audit.api.AuditApiPurityProbe;
import com.eaio.audit.infrastructure.persistence.mapper.AuditEventMapper;
import com.eaio.audit.infrastructure.persistence.mapper.FinTrailMapper;
import com.eaio.audit.infrastructure.persistence.mapper.LoginLogMapper;
import com.eaio.audit.infrastructure.persistence.mapper.PermChangeMapper;
import com.eaio.common.api.BusinessErrorCode;
import com.eaio.common.api.ErrorCode;
import com.baomidou.mybatisplus.annotation.TableName;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.apache.ibatis.annotations.Mapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.JavaPackage;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Repository;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class ArchitectureTest {

    private static final ApplicationModules MODULES = ApplicationModules.of(EaioApplication.class);

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.eaio");

    private static final String COMMON = "com.eaio.common..";

    private static final List<String> MODULE_NAMES = List.of("app", "platform", "iam", "audit", "workflow",
            "approval", "mdm", "oa", "portal", "common");

    @Test
    @DisplayName("Modulith 校验：模块边界与无循环依赖（唯一落点：应用壳）")
    void moduleBoundariesHold() {
        MODULES.verify();
    }

    @Test
    @DisplayName("模块登记完备：应用壳与平台模块的根包都显式声明 @ApplicationModule")
    void everyModuleIsDeclared() {
        List<String> declared = MODULES.stream()
                .map(module -> module.getIdentifier().toString())
                .toList();

        assertThat(declared).as("发现到的模块必须与登记表逐一对应：新增模块忘记登记（这里与 eaio.flyway.modules）即失败")
                .containsExactlyInAnyOrderElementsOf(MODULE_NAMES);
        for (ApplicationModule module : MODULES.stream().toList()) {
            String base = module.getBasePackage().getName();
            assertThat(packageInfoOf(base))
                    .as("模块 %s 的根包缺少 package-info.java（模块侧登记，见 P0 册 3.1.3）", base)
                    .isNotBlank();
        }
    }

    @Test
    @DisplayName("命名接口完备：有 api 包的模块必须在 package-info 上写 @NamedInterface(\"api\")")
    void everyApiPackageIsNamedInterface() {
        for (String module : MODULE_NAMES) {
            Resource[] packageInfos = resources("classpath*:com/eaio/" + module + "/api/package-info.class");
            if (packageInfos.length == 0) {
                assertThat(resources("classpath*:com/eaio/" + module + "/api/*.class"))
                        .as("com.eaio.%s.api 有类却没有 package-info.java（缺 @NamedInterface）", module)
                        .isEmpty();
                continue;
            }
            if ("common".equals(module)) {
                continue;
            }
            assertThat(read(packageInfos[0]))
                    .as("com.eaio.%s.api 的 package-info 必须带 @NamedInterface(\"api\")", module)
                    .contains("NamedInterface");
        }
    }

    @Test
    @DisplayName("命名接口登记可见：Modulith 能列出 api 命名接口（P0 尚无声明，故只断言机制可用）")
    void namedInterfaceRegistryIsUsable() {
        List<String> named = new ArrayList<>();
        for (ApplicationModule module : MODULES.stream().toList()) {
            module.getNamedInterfaces().stream()
                    .forEach(namedInterface -> named.add(
                        module.getIdentifier() + ":" + namedInterface.getName()));
        }

        assertThat(named).as("common.api 必须被登记为 api 命名接口").anyMatch(entry -> entry.endsWith(":api"));
    }

    private static final String[] OUTSIDE_WORLD = {
        "java..", "javax..", "jakarta..", "org.springframework..", "org.slf4j..", "ch.qos.logback..",
        "org.flywaydb..", "org.postgresql..", "org.apache..", "io.lettuce..", "tools.jackson..",
        "com.fasterxml..", "com.tngtech.archunit..", "org.assertj..", "org.junit..",
    };

    private static final String[] ASSEMBLY_EXCEPTIONS = {
        "com.eaio.app.config..",
        "com.eaio.app.web..",
        "com.eaio.app.redis..",
    };

    @Test
    @DisplayName("跨模块依赖规则有效：装配例外清单之外的越界引用一律判违规")
    void crossModuleRuleHasTeeth() {
        List<String> allowed = new ArrayList<>(List.of("com.eaio.app..", "com.eaio.common.api..",
                "com.eaio.platform.api..", "com.eaio.app.config..", "com.eaio.app.web.."));
        allowed.addAll(List.of(OUTSIDE_WORLD));

        ArchRule rule = noClasses()
                .that().resideInAPackage("com.eaio.app..")
                .and().resideOutsideOfPackages(ASSEMBLY_EXCEPTIONS)
                .should().dependOnClassesThat().resideOutsideOfPackages(allowed.toArray(String[]::new))
                .allowEmptyShould(true);

        rule.check(CLASSES);
    }

    @Test
    @DisplayName("通用能力层纯净性：不依赖任何模块、不引 Web、不引持久层")
    void commonIsPure() {
        noClasses().that().resideInAPackage(COMMON)
                .should().dependOnClassesThat().resideInAnyPackage("com.eaio.app..", "com.eaio.platform..")
                .check(CLASSES);

        noClasses().that().resideInAPackage(COMMON)
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework.web..", "org.springframework.boot.web..",
                        "jakarta.servlet..", "org.springframework.http..")
                .check(CLASSES);

        noClasses().that().resideInAPackage(COMMON)
                .should().dependOnClassesThat().resideInAnyPackage(
                        "jakarta.persistence..", "org.apache.ibatis..", "javax.sql..",
                        "org.springframework.jdbc..", "org.springframework.data..")
                .check(CLASSES);
    }

    @Test
    @DisplayName("纯净性规则有效：控制组引 Web 类型会被判违规")
    void purityRuleHasTeeth() {
        ArchRule rule = noClasses().that().resideInAPackage(COMMON)
                .should().dependOnClassesThat().resideInAnyPackage("org.springframework.web..");

        assertThat(ruleViolated(rule, WebDependencyProbe.class))
                .as("通用能力层引用 Spring Web 类型必须被判违规")
                .isTrue();
    }

    @Test
    @DisplayName("错误码分段：通用段落在 10000–19999、业务段自 20000 起且每模块预留 1000 号")
    void errorCodeSegmentsHold() {
        assertThat(ErrorCode.SUCCESS.getCode()).isZero();
        assertThat(ErrorCode.BUSINESS_CODE_MIN).isEqualTo(20000);
        assertThat(ErrorCode.MODULE_CODE_SEGMENT).isEqualTo(1000);

        for (ErrorCode code : ErrorCode.values()) {
            int value = code.getCode();
            if (value == ErrorCode.SUCCESS_CODE) {
                continue;
            }
            assertThat(value)
                    .as("通用段错误码 %s 越界（%d）", code.name(), value)
                    .isBetween(ErrorCode.GENERIC_CODE_MIN, ErrorCode.GENERIC_CODE_MAX);
        }
    }

    @Test
    @DisplayName("错误码分段规则有效：越界数值会被判违规（控制组）")
    void errorCodeSegmentRuleHasTeeth() {
        assertThat(isInsideGenericSegment(20000)).as("业务段号码不得被通用段接受").isFalse();
        assertThat(isInsideGenericSegment(9999)).as("10000 以下的号码不得被通用段接受").isFalse();
        assertThat(isInsideGenericSegment(10000)).isTrue();
        assertThat(isInsideGenericSegment(19999)).isTrue();
    }

    @Test
    @DisplayName("规则作用面非空：被扫描的类里确实有通用能力层（否则纯净性规则永远绿）")
    void rulesHaveNonEmptyScope() {
        long commonClasses = CLASSES.stream()
                .filter(javaClass -> javaClass.getPackageName().startsWith("com.eaio.common"))
                .count();

        assertThat(commonClasses).as("com.eaio.common 必须出现在被扫描的类里").isPositive();
        assertThat(MODULES.stream().count()).isPositive();
    }

    private static boolean isInsideGenericSegment(int code) {
        return code >= ErrorCode.GENERIC_CODE_MIN && code <= ErrorCode.GENERIC_CODE_MAX;
    }


    private static final Map<String, Integer> ERROR_CODE_SEGMENTS = Map.of(
            "platform", 20000,
            "iam", 21000,
            "audit", 22000,
            "workflow", 23000,
            "approval", 24000,
            "mdm", 25000,
            "oa", 26000,
            "portal", 27000);

    private static final List<String> BUSINESS_MODULE_PACKAGES = List.of(
            "com.eaio.iam..", "com.eaio.audit..", "com.eaio.workflow..", "com.eaio.approval..",
            "com.eaio.mdm..", "com.eaio.report..", "com.eaio.oa..", "com.eaio.portal..", "com.eaio.ai..");

    private static final List<String> PLATFORM_INTERNAL_PACKAGES = List.of(
            "com.eaio.platform.application..", "com.eaio.platform.domain..", "com.eaio.platform.infrastructure..");

    @Test
    @DisplayName("错误码落段：每个业务模块都有 *ErrorCode 枚举，且每个码落本模块段、不与通用段重号、模块内不重号")
    void moduleErrorCodesWithinSegment() {
        assertThat(ERROR_CODE_SEGMENTS).as("登记表必须覆盖 platform 的段（P1 册 6.1）")
                .containsEntry("platform", 20000);

        assertThat(errorCodeEnums(CLASSES).stream()
                .map(JavaClass::getName)
                .filter(name -> name.startsWith("com.eaio.platform."))
                .toList())
                .as("平台必须有 PlatformErrorCode（P1 册 7.1，M1 交付物）")
                .containsExactly("com.eaio.platform.api.PlatformErrorCode");
        assertThat(missingErrorCodeEnums(CLASSES, MODULE_NAMES))
                .as("业务模块必须首版即建错误码枚举，不得借用通用段（P1-1 册 A2）")
                .isEmpty();
        assertThat(errorCodeViolations(CLASSES, ERROR_CODE_SEGMENTS))
                .as("平台错误码必须落在 20000–20999")
                .isEmpty();
    }

    @Test
    @DisplayName("错误码段登记覆盖：每个业务模块都要在段表里登记（新增模块忘登记即失败）")
    void errorCodeSegmentsCoverEveryBusinessModule() {
        List<String> businessModules = MODULE_NAMES.stream()
                .filter(module -> !"app".equals(module) && !"common".equals(module))
                .toList();

        assertThat(ERROR_CODE_SEGMENTS.keySet())
                .as("业务模块 %s 必须在错误码段表登记（P1 册 6.1）", businessModules)
                .containsAll(businessModules);
    }

    @Test
    @DisplayName("错误码落段规则有效：越界 / 与通用段重号 / 模块内重号 / 缺枚举 都被抓到")
    void moduleErrorCodesWithinSegmentRuleHasTeeth() {
        JavaClasses probes = new ClassFileImporter().importClasses(
                OutOfSegmentErrorCode.class, GenericSegmentClashErrorCode.class, DuplicatedWithinModuleErrorCode.class);

        assertThat(errorCodeViolations(probes, Map.of("arch", 20000)))
                .as("三类问题都要被抓到（10000 那条既越界又与通用段重号，因此报两条）")
                .hasSize(4)
                .allSatisfy(violation -> assertThat(violation).contains("com.eaio.arch.probes"))
                .anySatisfy(violation -> assertThat(violation).contains("OutOfSegmentErrorCode", "越界"))
                .anySatisfy(violation -> assertThat(violation).contains("GenericSegmentClashErrorCode", "与通用段重号"))
                .anySatisfy(violation -> assertThat(violation).contains("DuplicatedWithinModuleErrorCode", "重号"));
        assertThat(missingErrorCodeEnums(probes, List.of("probe")))
                .as("模块没有错误码枚举必须被判违规（A2 分支的牙齿）")
                .hasSize(1)
                .allSatisfy(violation -> assertThat(violation).contains("probe", "缺少"));
    }

    @Test
    @DisplayName("平台内部层：非 platform 的类不得依赖 application/domain/infrastructure")
    void platformInternalIsNotReferenced() {
        noOutsiderUsesInternals("com.eaio.platform..", PLATFORM_INTERNAL_PACKAGES).check(CLASSES);

        assertThat(PLATFORM_INTERNAL_PACKAGES).as("内部层清单必须与 P1 册 6.3 一致")
                .containsExactlyInAnyOrder("com.eaio.platform.application..", "com.eaio.platform.domain..",
                        "com.eaio.platform.infrastructure..");
    }

    @Test
    @DisplayName("平台内部层规则有效：控制组（平台之外的类引用内部层）被判违规并指名到类")
    void platformInternalIsNotReferencedRuleHasTeeth() {
        ArchRule rule = noOutsiderUsesInternals("com.eaio.platform..", List.of("com.eaio.arch.probes.internal.."));

        assertThat(violationMessageOf(rule, OwnerProbe.class, InternalProbe.class))
                .as("外部类引用模块内部层必须被判违规")
                .contains("OwnerProbe");
    }

    @Test
    @DisplayName("platform 零反向依赖：不得依赖任何业务模块（含其 api 包，ADR-0005）")
    void platformDoesNotDependOnBusinessModules() {
        noDependencyOn("com.eaio.platform..", BUSINESS_MODULE_PACKAGES).check(CLASSES);

        assertThat(BUSINESS_MODULE_PACKAGES).as("清单必须覆盖 P1 册 2.4.2 列出的全部业务模块")
                .hasSize(9).contains("com.eaio.iam..", "com.eaio.audit..");
    }

    @Test
    @DisplayName("零反向依赖规则有效：控制组（模块引用被禁包）被判违规")
    void platformDoesNotDependOnBusinessModulesRuleHasTeeth() {
        ArchRule rule = noDependencyOn("com.eaio.arch.probes.owner..", List.of("com.eaio.arch.probes.internal.."));

        assertThat(violationMessageOf(rule, OwnerProbe.class, InternalProbe.class))
                .as("被禁包一旦被引用就必须判违规")
                .contains("OwnerProbe");
    }

    @Test
    @DisplayName("平台模块声明：allowedDependencies 只允许 common 及其命名接口")
    void platformModuleAllowedDependencies() {
        List<String> allowed = allowedDependenciesOf("com.eaio.platform");

        assertThat(allowed).as("P1 必须显式声明依赖（P0 是空注解）").isNotEmpty();
        assertThat(allowedDependencyViolations(allowed))
                .as("allowedDependencies 里不得出现 common 及其命名接口之外的目标")
                .isEmpty();
    }

    @Test
    @DisplayName("模块声明规则有效：出现业务模块或未登记的命名接口即判违规（控制组）")
    void platformModuleAllowedDependenciesRuleHasTeeth() {
        assertThat(allowedDependencyViolations(List.of("common", "common::api", "iam")))
                .as("声明依赖 iam 必须被判违规")
                .hasSize(1)
                .allSatisfy(violation -> assertThat(violation).contains("iam"));
        assertThat(allowedDependencyViolations(List.of("common", "common::redis")))
                .as("common 下未登记为 api 命名接口的包同样不得出现")
                .hasSize(1);
    }

    private static final List<Class<?>> AUDIT_FLOW_MAPPERS = List.of(
            AuditEventMapper.class, LoginLogMapper.class, PermChangeMapper.class, FinTrailMapper.class);

    private static final Pattern AUDIT_WRITE_METHOD_PATTERN =
            Pattern.compile("^(update|delete|remove|truncate).*", Pattern.CASE_INSENSITIVE);

    private static final List<String> AUDIT_INTERNAL_PACKAGES = List.of(
            "com.eaio.audit.application..", "com.eaio.audit.domain..",
            "com.eaio.audit.infrastructure..");

    @Test
    @DisplayName("A7 审计流水仓储只增不改：四张流水 Mapper 无 update/delete/remove/truncate 路径且作用面非空")
    void auditFlowRepositoriesAreAppendOnly() {
        assertThat(AUDIT_FLOW_MAPPERS).hasSize(4);
        for (Class<?> mapper : AUDIT_FLOW_MAPPERS) {
            assertThat(mapper.getDeclaredMethods())
                    .as("审计流水仓储 %s 必须有方法（防止规则作用面为空）", mapper.getName())
                    .isNotEmpty();
        }

        assertThat(auditWriteMethodViolations(AUDIT_FLOW_MAPPERS))
                .as("审计流水仓储只允许 INSERT/SELECT（DD-P1-5 6.4.2-a，A7）")
                .isEmpty();
    }

    @Test
    @DisplayName("A7 规则有效：控制组仓储的 update/delete/remove/truncate 方法必须被判违规并指名")
    void auditAppendOnlyRuleHasTeeth() {
        List<String> violations = auditWriteMethodViolations(List.of(AuditAppendOnlyProbe.class));

        assertThat(violations).hasSize(4);
        assertThat(violations).anySatisfy(violation -> assertThat(violation)
                .contains("AuditAppendOnlyProbe", "updateById"));
        assertThat(violations).anySatisfy(violation -> assertThat(violation)
                .contains("AuditAppendOnlyProbe", "deleteById"));
        assertThat(violations).anySatisfy(violation -> assertThat(violation)
                .contains("AuditAppendOnlyProbe", "remove"));
        assertThat(violations).anySatisfy(violation -> assertThat(violation)
                .contains("AuditAppendOnlyProbe", "truncate"));
    }

    @Test
    @DisplayName("A8 跨模块只经 audit.api：外部模块不得依赖 audit 的 application/domain/infrastructure")
    void auditInternalsAreNotReferencedOutsideApi() {
        noOutsiderUsesInternals("com.eaio.audit..", AUDIT_INTERNAL_PACKAGES).check(CLASSES);

        assertThat(AUDIT_INTERNAL_PACKAGES).as("A8 禁止清单必须与台账 A2 一致")
                .containsExactlyInAnyOrder("com.eaio.audit.application..", "com.eaio.audit.domain..",
                        "com.eaio.audit.infrastructure..");
    }

    @Test
    @DisplayName("A8 规则有效：控制组外部类引用 audit.infrastructure 必须被判违规并指名到类")
    void auditInternalBoundaryRuleHasTeeth() {
        ArchRule rule = noOutsiderUsesInternals("com.eaio.audit..", AUDIT_INTERNAL_PACKAGES);

        assertThat(violationMessageOf(rule, AuditA8OwnerProbe.class, AuditEventMapper.class))
                .as("外部模块引用 audit 内部层必须被判违规")
                .contains("AuditA8OwnerProbe");
    }

    @Test
    @DisplayName("A8 设计册口径（DD-P1-5 6.3）：audit.api 包不得依赖 Spring Web/MyBatis/JPA 持久层")
    void auditApiPackageIsPureFromWebAndPersistence() {
        noClasses().that().resideInAPackage("com.eaio.audit.api..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework.web..", "org.apache.ibatis..", "jakarta.persistence..")
                .check(CLASSES);
    }

    @Test
    @DisplayName("A8 设计册口径控制组：audit.api 探针引用 Web 类型必须被判违规并指名")
    void auditApiPurityRuleHasTeeth() {
        ArchRule rule = noClasses().that().resideInAPackage("com.eaio.audit.api..")
                .should().dependOnClassesThat().resideInAnyPackage("org.springframework.web..");

        assertThat(ruleViolated(rule, AuditApiPurityProbe.class))
                .as("audit.api 包引用 Spring Web 类型必须被判违规")
                .isTrue();
    }

    private static List<String> auditWriteMethodViolations(List<Class<?>> repositories) {
        List<String> violations = new ArrayList<>();
        for (Class<?> repository : repositories) {
            for (Method method : repository.getMethods()) {
                if (AUDIT_WRITE_METHOD_PATTERN.matcher(method.getName()).matches()
                        || method.isAnnotationPresent(org.apache.ibatis.annotations.Update.class)
                        || method.isAnnotationPresent(org.apache.ibatis.annotations.Delete.class)) {
                    violations.add(repository.getName() + "#" + method.getName()
                            + " 存在改删路径，审计流水仓储只允许 INSERT/SELECT");
                }
            }
        }
        return violations;
    }

    @Test
    @DisplayName("事件 record：前两个组件必须是 eventId/occurredAt（P1 册 3.9.1；幂等键 + 业务发生时间）")
    void eventRecordsHaveEventIdFirst() {
        List<JavaClass> events = eventRecords(CLASSES);

        assertThat(events).as("作用面非空：P1 起必须有事件 record（首个是 ParamChangedEvent）").isNotEmpty();
        assertThat(eventIdViolations(events)).isEmpty();
    }

    @Test
    @DisplayName("eventId/occurredAt 位次规则有效：两个控制组（首位错、二位错）都被抓到并点名")
    void eventRecordsHaveEventIdFirstRuleHasTeeth() {
        JavaClasses probes = new ClassFileImporter().importClasses(BadEventProbe.class, MissingOccurredAtProbe.class);
        List<String> violations = eventIdViolations(eventRecords(probes));

        assertThat(violations).as("两个控制组各判一条").hasSize(2);
        assertThat(violations).anySatisfy(violation -> assertThat(violation)
                .contains("BadEventProbe", "第一个组件必须是 eventId"));
        assertThat(violations).anySatisfy(violation -> assertThat(violation)
                .contains("MissingOccurredAtProbe", "第二个组件必须是 occurredAt"));
    }

    @Test
    @DisplayName("oa 模块声明：allowedDependencies 仅限 common 与通用能力模块的 api 命名接口")
    void oaModuleAllowedDependencies() {
        List<String> allowed = allowedDependenciesOf("com.eaio.oa");

        assertThat(allowed).containsExactlyInAnyOrder("common", "common::api", "platform::api", "iam::api",
                "audit::api", "approval::api");
    }

    @Test
    @DisplayName("oa api 纯净性：com.eaio.oa.api 不引用 oa 实现包")
    void oaApiIsPure() {
        noClasses().that().resideInAPackage("com.eaio.oa.api..")
                .should().dependOnClassesThat().resideInAnyPackage("com.eaio.oa.todo..", "com.eaio.oa.schedule..",
                        "com.eaio.oa.meeting..", "com.eaio.oa.doc..", "com.eaio.oa.kb..", "com.eaio.oa.message..",
                        "com.eaio.oa.event..", "com.eaio.oa.support..", "com.eaio.oa.infrastructure..",
                        "com.eaio.oa.application..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    @DisplayName("oa 依赖方向：只依赖通用能力模块与 common，不被 platform/iam/audit 反向依赖")
    void oaDependencyDirection() {
        noDependencyOn("com.eaio.oa..", List.of("com.eaio.mdm..", "com.eaio.workflow..", "com.eaio.portal..",
                "com.eaio.ai..", "com.eaio.report..")).check(CLASSES);
        noDependencyOn("com.eaio.platform..", List.of("com.eaio.oa..")).check(CLASSES);
        noDependencyOn("com.eaio.iam..", List.of("com.eaio.oa..")).check(CLASSES);
        noDependencyOn("com.eaio.audit..", List.of("com.eaio.oa..")).check(CLASSES);
        noDependencyOn("com.eaio.approval..", List.of("com.eaio.oa..")).check(CLASSES);
    }

    @Test
    @DisplayName("audit 依赖方向：不反向依赖 portal，告警通知经 audit.api.AuditNotifyPort SPI 注入")
    void auditDoesNotDependOnPortal() {
        noDependencyOn("com.eaio.audit..", List.of("com.eaio.portal..")).check(CLASSES);
    }

    @Test
    @DisplayName("portal 模块声明：allowedDependencies 仅限 common 与 platform/iam/audit/oa 的 api 命名接口")
    void portalModuleAllowedDependencies() {
        List<String> allowed = allowedDependenciesOf("com.eaio.portal");

        assertThat(allowed).containsExactlyInAnyOrder("common", "common::api", "platform::api", "iam::api",
                "audit::api", "oa::api");
    }

    @Test
    @DisplayName("portal api 纯净性：com.eaio.portal.api 不引用 portal 实现包")
    void portalApiIsPure() {
        noClasses().that().resideInAPackage("com.eaio.portal.api..")
                .should().dependOnClassesThat().resideInAnyPackage("com.eaio.portal.workbench..",
                        "com.eaio.portal.message..", "com.eaio.portal.notify..", "com.eaio.portal.profile..",
                        "com.eaio.portal.handover..", "com.eaio.portal.event..", "com.eaio.portal.support..",
                        "com.eaio.portal.infrastructure..", "com.eaio.portal.application..",
                        "com.eaio.portal.domain..")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    @DisplayName("portal 依赖方向：只依赖声明的通用能力 api；不被 platform/iam/audit/oa 反向依赖")
    void portalDependencyDirection() {
        noDependencyOn("com.eaio.portal..", List.of("com.eaio.approval..", "com.eaio.workflow..",
                "com.eaio.mdm..", "com.eaio.ai..", "com.eaio.report..")).check(CLASSES);
        noDependencyOn("com.eaio.platform..", List.of("com.eaio.portal..")).check(CLASSES);
        noDependencyOn("com.eaio.iam..", List.of("com.eaio.portal..")).check(CLASSES);
        noDependencyOn("com.eaio.audit..", List.of("com.eaio.portal..")).check(CLASSES);
        noDependencyOn("com.eaio.oa..", List.of("com.eaio.portal..")).check(CLASSES);
    }

    @Test
    @DisplayName("portal 事件契约：消费 iam.api.events.OrgLifecycleChangedEvent，九字段顺序冻结（#69）")
    void portalConsumedEventContract() {
        List<JavaClass> events = CLASSES.stream()
                .filter(javaClass -> javaClass.getName().endsWith(".OrgLifecycleChangedEvent"))
                .toList();

        assertThat(events).as("portal 交接消费的 OrgLifecycleChangedEvent 必须存在（#69 最终契约）")
                .hasSize(1);
        JavaClass event = events.get(0);
        assertThat(event.getPackageName())
                .as("OrgLifecycleChangedEvent 最终只能位于 com.eaio.iam.api.events（#69）")
                .isEqualTo("com.eaio.iam.api.events");
        RecordComponent[] components = event.reflect().getRecordComponents();
        assertThat(components).isNotNull();
        assertThat(Arrays.stream(components).map(RecordComponent::getName).toList())
                .containsExactly("eventId", "occurredAt", "nodeId", "fromState", "toState", "reason",
                        "affectedUserCount", "handoverToOrgId", "operatorId");
    }

    @Test
    @DisplayName("MyBatis Mapper bean 名全局唯一：跨模块默认/显式命名不得重名（#82）")
    void mybatisMapperBeanNamesAreUniqueAcrossModules() {
        List<MapperBean> mappers = mybatisMappers();

        assertThat(mappers).as("作用面非空：必须扫描到 MyBatis @Mapper 接口").isNotEmpty();

        Map<String, List<MapperBean>> byBeanName = mappers.stream()
                .collect(Collectors.groupingBy(MapperBean::beanName, LinkedHashMap::new, Collectors.toList()));
        List<String> violations = new ArrayList<>();
        byBeanName.forEach((beanName, group) -> {
            if (group.size() > 1) {
                violations.add("Mapper bean 名 '" + beanName + "' 同时被 " + group.size() + " 个接口使用："
                        + group.stream().map(MapperBean::className).collect(Collectors.joining("、"))
                        + "；跨模块 Mapper 的默认/显式 bean 名不得重名（#82）");
            }
        });

        assertThat(violations).as("跨模块 Mapper 默认/显式 bean 名必须全局唯一").isEmpty();
    }

    @Test
    @DisplayName("跨模块同名 Mapper 消歧：冲突组显式 bean 名必须带模块前缀；唯一命名 Mapper 不强制改名（#82）")
    void crossModuleDuplicateMapperNamesAreModulePrefixed() {
        List<MapperBean> mappers = mybatisMappers();
        Map<String, List<MapperBean>> bySimpleName = mappers.stream()
                .collect(Collectors.groupingBy(MapperBean::simpleName, LinkedHashMap::new, Collectors.toList()));

        List<String> conflictGroups = new ArrayList<>();
        List<String> violations = new ArrayList<>();
        for (List<MapperBean> group : bySimpleName.values()) {
            long moduleCount = group.stream().map(MapperBean::module).distinct().count();
            if (moduleCount < 2) {
                continue;
            }
            String simpleName = group.get(0).simpleName();
            conflictGroups.add(simpleName);

            List<MapperBean> bareDefaults = group.stream()
                    .filter(mapper -> mapper.explicitName() == null)
                    .toList();
            if (bareDefaults.size() > 1) {
                violations.add("跨模块同名 Mapper '" + simpleName + "' 有 " + bareDefaults.size()
                        + " 个接口仍使用裸默认 bean 名 '" + Introspector.decapitalize(simpleName) + "'："
                        + bareDefaults.stream().map(MapperBean::className).collect(Collectors.joining("、"))
                        + "；冲突侧必须显式声明带模块前缀的 bean 名（如 @Repository(\"<模块>"
                        + Introspector.decapitalize(simpleName) + "\")）");
            }
            for (MapperBean mapper : group) {
                if (mapper.explicitName() != null && !mapper.explicitName().startsWith(mapper.module())) {
                    violations.add(mapper.className() + " 的显式 bean 名 '" + mapper.explicitName()
                            + "' 必须以所属模块前缀 '" + mapper.module() + "' 开头");
                }
            }
        }

        assertThat(conflictGroups)
                .as("作用面非空：iam/portal 的 EventConsumeRecordMapper 跨模块同名冲突必须在扫描范围内（#82 回归锚点）")
                .contains("EventConsumeRecordMapper");
        assertThat(violations).as("跨模块同名 Mapper 必须用带模块前缀的显式 bean 名消歧").isEmpty();
    }

    private static List<MapperBean> mybatisMappers() {
        List<MapperBean> mappers = new ArrayList<>();
        for (JavaClass javaClass : CLASSES) {
            if (!javaClass.isInterface() || javaClass.getName().contains("$")) {
                continue;
            }
            Class<?> type;
            try {
                type = Class.forName(javaClass.getName(), false, ArchitectureTest.class.getClassLoader());
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException("无法加载 Mapper 接口：" + javaClass.getName(), e);
            }
            if (!type.isAnnotationPresent(Mapper.class)) {
                continue;
            }
            String module = moduleOf(javaClass.getPackageName());
            String simpleName = type.getSimpleName();
            String explicitName = explicitMapperBeanName(type);
            String beanName = explicitName != null ? explicitName : Introspector.decapitalize(simpleName);
            mappers.add(new MapperBean(module, simpleName, type.getName(), beanName, explicitName));
        }
        return mappers;
    }

    private static String explicitMapperBeanName(Class<?> type) {
        Repository repository = type.getAnnotation(Repository.class);
        if (repository != null && !repository.value().isBlank()) {
            return repository.value();
        }
        Component component = type.getAnnotation(Component.class);
        if (component != null && !component.value().isBlank()) {
            return component.value();
        }
        return null;
    }

    private record MapperBean(String module, String simpleName, String className, String beanName,
                              String explicitName) {
    }

    private static final List<String> OA_PERMISSION_CODES = List.of(
            "oa:todo:list", "oa:todo:create", "oa:todo:complete", "oa:todo:cancel",
            "oa:schedule:list", "oa:schedule:create", "oa:schedule:edit", "oa:schedule:delete",
            "oa:schedule:respond", "oa:meetingRoom:list", "oa:meetingRoom:create", "oa:meetingRoom:edit",
            "oa:meetingRoom:delete", "oa:meeting:list", "oa:meeting:book", "oa:meeting:cancel",
            "oa:meeting:minutes", "oa:doc:list", "oa:doc:read", "oa:doc:create", "oa:doc:edit", "oa:doc:upload",
            "oa:doc:permission", "oa:doc:download", "oa:doc:delete", "oa:kb:list", "oa:kb:create", "oa:kb:edit",
            "oa:kbArticle:list", "oa:kbArticle:read", "oa:kbArticle:create", "oa:kbArticle:edit",
            "oa:kbArticle:publish", "oa:kbArticle:archive", "oa:kbArticle:delete", "oa:message:list",
            "oa:message:send", "oa:message:group");

    private static final List<String> OA_READ_ACTION_PREFIXES = List.of("Get", "List", "Tree", "Download");

    private static final Pattern OA_CODE_PATTERN = Pattern.compile("oa:[a-zA-Z]+:[a-zA-Z]+");

    @Test
    @DisplayName("oa 表前缀 A8：实体 @TableName 全部落在 eaio_oa Schema")
    void oaEntitiesUseOaSchemaTablePrefix() throws ClassNotFoundException {
        List<String> entities = CLASSES.stream()
                .map(JavaClass::getName)
                .filter(name -> name.startsWith("com.eaio.oa."))
                .filter(name -> !name.contains("$"))
                .toList();
        List<String> withTable = new ArrayList<>();
        for (String name : entities) {
            Class<?> type = Class.forName(name);
            TableName tableName = type.getAnnotation(TableName.class);
            if (tableName == null) {
                continue;
            }
            withTable.add(name);
            assertThat(tableName.value()).as("%s 的表名必须带 eaio_oa. 前缀", name).startsWith("eaio_oa.");
        }
        assertThat(withTable).as("oa 实体必须声明 @TableName").isNotEmpty();
    }

    @Test
    @DisplayName("oa 控制器 A8：全部 POST + @PreAuthorize，权限码与设计册 38 个逐字一致且不越段")
    void oaControllersDeclareAuthorities() throws ClassNotFoundException {
        List<Class<?>> controllers = oaControllers();
        assertThat(controllers).as("oa 必须交付 REST 控制器").isNotEmpty();
        Set<String> used = new TreeSet<>();
        List<String> violations = new ArrayList<>();
        for (Class<?> controller : controllers) {
            for (var method : controller.getDeclaredMethods()) {
                if (!java.lang.reflect.Modifier.isPublic(method.getModifiers())) {
                    continue;
                }
                boolean post = method.isAnnotationPresent(
                        org.springframework.web.bind.annotation.PostMapping.class);
                boolean other = method.isAnnotationPresent(org.springframework.web.bind.annotation.GetMapping.class)
                        || method.isAnnotationPresent(org.springframework.web.bind.annotation.PutMapping.class)
                        || method.isAnnotationPresent(org.springframework.web.bind.annotation.DeleteMapping.class)
                        || method.isAnnotationPresent(org.springframework.web.bind.annotation.PatchMapping.class);
                if (!post && !other) {
                    continue;
                }
                if (!post || other) {
                    violations.add(controller.getName() + "#" + method.getName() + " 必须是且只能是 @PostMapping");
                    continue;
                }
                org.springframework.security.access.prepost.PreAuthorize preAuthorize =
                        method.getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class);
                if (preAuthorize == null) {
                    violations.add(controller.getName() + "#" + method.getName() + " 缺少 @PreAuthorize");
                    continue;
                }
                Matcher matcher = OA_CODE_PATTERN.matcher(preAuthorize.value());
                boolean found = false;
                while (matcher.find()) {
                    used.add(matcher.group());
                    found = true;
                }
                if (!found) {
                    violations.add(controller.getName() + "#" + method.getName() + " 未声明 oa 权限码");
                }
                String[] paths = method.getAnnotation(
                        org.springframework.web.bind.annotation.PostMapping.class).value();
                String path = paths.length > 0 ? paths[0] : "";
                String action = path.contains("/") ? path.substring(path.lastIndexOf('/') + 1) : path;
                if (action.isBlank()) {
                    violations.add(controller.getName() + "#" + method.getName() + " 未声明动作路径");
                } else if (OA_READ_ACTION_PREFIXES.stream().anyMatch(action::startsWith)
                        && !action.matches("(Get|List|Tree|Download)([A-Z][A-Za-z0-9]*)?")) {
                    violations.add(controller.getName() + "#" + method.getName() + " 只读动作命名不规范: " + action);
                }
            }
        }
        assertThat(violations).as("oa 控制器映射与权限声明必须符合 A8").isEmpty();
        assertThat(used).as("控制器使用的 oa 权限码必须与设计册 7.2 的 38 个逐字一致")
                .containsExactlyInAnyOrderElementsOf(OA_PERMISSION_CODES);
    }

    @Test
    @DisplayName("oa 写接口幂等声明 A8：控制器仅 POST，写动作不借用只读前缀（写接口由全局幂等过滤器强制 Idempotency-Key）")
    void oaEndpointNamingMatchesIdempotency() throws ClassNotFoundException {
        List<String> writeActions = new ArrayList<>();
        for (Class<?> controller : oaControllers()) {
            for (var method : controller.getDeclaredMethods()) {
                org.springframework.web.bind.annotation.PostMapping post = method.getAnnotation(
                        org.springframework.web.bind.annotation.PostMapping.class);
                if (post == null) {
                    continue;
                }
                String path = post.value().length > 0 ? post.value()[0] : "";
                String action = path.contains("/") ? path.substring(path.lastIndexOf('/') + 1) : path;
                if (OA_READ_ACTION_PREFIXES.stream().noneMatch(action::startsWith)) {
                    writeActions.add(action);
                }
            }
        }
        assertThat(writeActions).as("必须存在写接口且写动作不以只读前缀开头").isNotEmpty();
        assertThat(writeActions).allSatisfy(action ->
                assertThat(action).matches("[A-Z][A-Za-z0-9]+"));
        assertThat(writeActions).isNotEmpty();
    }

    private static final List<String> PORTAL_PERMISSION_CODES = List.of(
            "portal:message:list", "portal:message:receipt", "portal:notify:list",
            "portal:notify:retry", "portal:notify:send", "portal:quickEntry:manage");

    private static final List<String> PORTAL_READ_ACTION_PREFIXES = List.of("Get", "List");

    private static final Pattern PORTAL_CODE_PATTERN = Pattern.compile("portal:[a-zA-Z]+:[a-zA-Z]+");

    private static final Pattern PORTAL_CROSS_SCHEMA_PATTERN = Pattern.compile("eaio_(?!portal\\.)[a-z]+\\.");

    @Test
    @DisplayName("portal 表前缀 A8：实体 @TableName 与迁移建表全部落在 eaio_portal Schema，无跨 Schema 引用")
    void portalEntitiesUsePortalSchemaTablePrefix() throws ClassNotFoundException, IOException {
        List<String> withTable = new ArrayList<>();
        for (JavaClass javaClass : CLASSES) {
            if (!javaClass.getPackageName().startsWith("com.eaio.portal.")
                    || javaClass.getName().contains("$")) {
                continue;
            }
            TableName tableName = Class.forName(javaClass.getName()).getAnnotation(TableName.class);
            if (tableName != null) {
                withTable.add(javaClass.getName());
                assertThat(tableName.value()).as("%s 的表名必须带 eaio_portal. 前缀", javaClass.getName())
                        .startsWith("eaio_portal.");
            }
        }
        assertThat(withTable).as("portal 实体必须声明 @TableName").isNotEmpty();

        List<String> createTables = new ArrayList<>();
        for (Resource resource : new PathMatchingResourcePatternResolver()
                .getResources("classpath*:db/migration/portal/*.sql")) {
            String sql = new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertThat(PORTAL_CROSS_SCHEMA_PATTERN.matcher(sql).find())
                    .as("%s 不得跨 Schema 引用", resource.getFilename()).isFalse();
            Matcher matcher = Pattern.compile("CREATE\\s+TABLE\\s+([a-zA-Z0-9_]+\\.[a-zA-Z0-9_]+)",
                    Pattern.CASE_INSENSITIVE).matcher(sql);
            while (matcher.find()) {
                createTables.add(matcher.group(1));
            }
        }
        assertThat(createTables).as("portal 迁移必须建表").isNotEmpty()
                .allSatisfy(table -> assertThat(table).startsWith("eaio_portal."));
    }

    @Test
    @DisplayName("portal 控制器 A8：全部 POST + @PreAuthorize（登录即可端点声明 isAuthenticated()），权限码与设计册逐字一致")
    void portalControllersDeclareAuthorities() throws ClassNotFoundException {
        List<Class<?>> controllers = new ArrayList<>();
        for (JavaClass javaClass : CLASSES) {
            if (!javaClass.getPackageName().startsWith("com.eaio.portal.")
                    || javaClass.getName().contains("$")) {
                continue;
            }
            Class<?> type = Class.forName(javaClass.getName());
            if (type.isAnnotationPresent(org.springframework.web.bind.annotation.RestController.class)) {
                controllers.add(type);
            }
        }
        assertThat(controllers).as("portal 必须交付 REST 控制器").isNotEmpty();
        Set<String> used = new TreeSet<>();
        List<String> violations = new ArrayList<>();
        for (Class<?> controller : controllers) {
            for (var method : controller.getDeclaredMethods()) {
                if (!java.lang.reflect.Modifier.isPublic(method.getModifiers())) {
                    continue;
                }
                boolean post = method.isAnnotationPresent(
                        org.springframework.web.bind.annotation.PostMapping.class);
                boolean other = method.isAnnotationPresent(org.springframework.web.bind.annotation.GetMapping.class)
                        || method.isAnnotationPresent(org.springframework.web.bind.annotation.PutMapping.class)
                        || method.isAnnotationPresent(org.springframework.web.bind.annotation.DeleteMapping.class)
                        || method.isAnnotationPresent(org.springframework.web.bind.annotation.PatchMapping.class);
                if (!post && !other) {
                    continue;
                }
                if (!post || other) {
                    violations.add(controller.getName() + "#" + method.getName() + " 必须是且只能是 @PostMapping");
                    continue;
                }
                org.springframework.security.access.prepost.PreAuthorize preAuthorize =
                        method.getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class);
                if (preAuthorize == null) {
                    violations.add(controller.getName() + "#" + method.getName() + " 缺少 @PreAuthorize");
                    continue;
                }
                Matcher matcher = PORTAL_CODE_PATTERN.matcher(preAuthorize.value());
                boolean found = false;
                while (matcher.find()) {
                    used.add(matcher.group());
                    found = true;
                }
                if (!found && !"isAuthenticated()".equals(preAuthorize.value())) {
                    violations.add(controller.getName() + "#" + method.getName()
                            + " 必须声明 portal 权限码或 isAuthenticated()");
                }
                String[] paths = method.getAnnotation(
                        org.springframework.web.bind.annotation.PostMapping.class).value();
                String path = paths.length > 0 ? paths[0] : "";
                String action = path.contains("/") ? path.substring(path.lastIndexOf('/') + 1) : path;
                if (action.isBlank()) {
                    violations.add(controller.getName() + "#" + method.getName() + " 未声明动作路径");
                } else if (PORTAL_READ_ACTION_PREFIXES.stream().anyMatch(action::startsWith)
                        && !action.matches("(Get|List)([A-Z][A-Za-z0-9]*)?")) {
                    violations.add(controller.getName() + "#" + method.getName() + " 只读动作命名不规范: " + action);
                }
            }
        }
        assertThat(violations).as("portal 控制器映射与权限声明必须符合 A8").isEmpty();
        assertThat(used).as("控制器使用的 portal 权限码必须与交付的 6 个逐字一致")
                .containsExactlyInAnyOrderElementsOf(PORTAL_PERMISSION_CODES);
    }

    @Test
    @DisplayName("portal 写接口幂等声明 A8：写动作不以只读前缀开头（写接口由全局幂等过滤器强制 Idempotency-Key）")
    void portalEndpointNamingMatchesIdempotency() throws ClassNotFoundException {
        List<String> writeActions = new ArrayList<>();
        for (JavaClass javaClass : CLASSES) {
            if (!javaClass.getPackageName().startsWith("com.eaio.portal.")
                    || javaClass.getName().contains("$")) {
                continue;
            }
            Class<?> type = Class.forName(javaClass.getName());
            if (!type.isAnnotationPresent(org.springframework.web.bind.annotation.RestController.class)) {
                continue;
            }
            for (var method : type.getDeclaredMethods()) {
                org.springframework.web.bind.annotation.PostMapping post = method.getAnnotation(
                        org.springframework.web.bind.annotation.PostMapping.class);
                if (post == null) {
                    continue;
                }
                String path = post.value().length > 0 ? post.value()[0] : "";
                String action = path.contains("/") ? path.substring(path.lastIndexOf('/') + 1) : path;
                if (PORTAL_READ_ACTION_PREFIXES.stream().noneMatch(action::startsWith)) {
                    writeActions.add(action);
                }
            }
        }
        assertThat(writeActions).as("必须存在写接口且写动作不以只读前缀开头").isNotEmpty()
                .allSatisfy(action -> assertThat(action).matches("[A-Z][A-Za-z0-9]+"));
    }

    private static List<Class<?>> oaControllers() throws ClassNotFoundException {
        List<Class<?>> controllers = new ArrayList<>();
        for (JavaClass javaClass : CLASSES) {
            if (!javaClass.getPackageName().startsWith("com.eaio.oa.")
                    || javaClass.getName().contains("$")) {
                continue;
            }
            Class<?> type = Class.forName(javaClass.getName());
            if (type.isAnnotationPresent(org.springframework.web.bind.annotation.RestController.class)) {
                controllers.add(type);
            }
        }
        return controllers;
    }

    private static ArchRule noOutsiderUsesInternals(String ownerPackage, List<String> internalPackages) {
        return noClasses().that().resideOutsideOfPackage(ownerPackage)
                .should().dependOnClassesThat().resideInAnyPackage(internalPackages.toArray(String[]::new));
    }

    private static ArchRule noDependencyOn(String ownerPackage, List<String> forbiddenPackages) {
        return noClasses().that().resideInAPackage(ownerPackage)
                .should().dependOnClassesThat().resideInAnyPackage(forbiddenPackages.toArray(String[]::new));
    }

    private static List<JavaClass> eventRecords(JavaClasses classes) {
        return classes.stream()
                .filter(JavaClass::isRecord)
                .filter(javaClass -> javaClass.getPackageName().contains(".events"))
                .toList();
    }

    private static List<String> eventIdViolations(List<JavaClass> events) {
        List<String> violations = new ArrayList<>();
        for (JavaClass event : events) {
            var components = event.reflect().getRecordComponents();
            if (components == null || components.length == 0 || !"eventId".equals(components[0].getName())) {
                violations.add(event.getName() + "：事件 record 的第一个组件必须是 eventId（消费侧幂等键），实际="
                        + (components == null || components.length == 0 ? "(无组件)" : components[0].getName()));
                continue;
            }
            if (MDM_OCCURRED_AT_LAST_EVENTS.contains(event.getName())
                    && components.length >= 2
                    && "occurredAt".equals(components[components.length - 1].getName())) {
                continue;
            }
            if (components.length < 2 || !"occurredAt".equals(components[1].getName())) {
                violations.add(event.getName() + "：事件 record 的第二个组件必须是 occurredAt（业务发生时间），实际="
                        + (components.length < 2 ? "(只有一个组件)" : components[1].getName()));
            }
        }
        return violations;
    }

    private static final Set<String> MDM_OCCURRED_AT_LAST_EVENTS = Set.of(
            "com.eaio.mdm.api.events.MasterDataChangedEvent",
            "com.eaio.mdm.api.events.MasterDataTypeChangedEvent",
            "com.eaio.oa.api.events.DocUploadedEvent");

    private static String violationMessageOf(ArchRule rule, Class<?>... controls) {
        try {
            rule.check(new ClassFileImporter().importClasses(controls));
        } catch (AssertionError violation) {
            return String.valueOf(violation.getMessage());
        }
        throw new AssertionError("控制组未被判违规：规则形同虚设");
    }

    private static List<String> errorCodeViolations(JavaClasses classes, Map<String, Integer> segments) {
        List<String> violations = new ArrayList<>();
        Map<String, Map<Integer, List<String>>> codesByModule = new LinkedHashMap<>();

        for (JavaClass javaClass : errorCodeEnums(classes)) {
            String module = moduleOf(javaClass.getPackageName());
            if (module == null || !segments.containsKey(module)) {
                continue;
            }
            for (Object constant : javaClass.reflect().getEnumConstants()) {
                int code = ((BusinessErrorCode) constant).getCode();
                String name = javaClass.getName() + "." + ((Enum<?>) constant).name();
                codesByModule.computeIfAbsent(module, key -> new LinkedHashMap<>())
                        .computeIfAbsent(code, key -> new ArrayList<>()).add(name);

                int start = segments.get(module);
                if (code != ErrorCode.SUCCESS_CODE && !isInsideSegment(code, start)) {
                    violations.add(name + "=" + code + " 越界（模块段 " + start + "–"
                            + (start + ErrorCode.MODULE_CODE_SEGMENT - 1) + "）");
                }
                if (isInsideGenericSegment(code)) {
                    violations.add(name + "=" + code + " 与通用段重号");
                }
            }
        }

        codesByModule.values().forEach(codes -> codes.forEach((code, names) -> {
            if (names.size() > 1) {
                violations.add("模块内重号 " + code + "：" + String.join("、", names));
            }
        }));

        return violations;
    }

    private static List<JavaClass> errorCodeEnums(JavaClasses classes) {
        return classes.stream()
                .filter(javaClass -> javaClass.isEnum() && javaClass.isAssignableTo(BusinessErrorCode.class))
                .toList();
    }

    private static List<String> missingErrorCodeEnums(JavaClasses classes, List<String> moduleNames) {
        List<JavaClass> enums = errorCodeEnums(classes);
        List<String> missing = new ArrayList<>();

        for (String module : moduleNames) {
            if ("app".equals(module) || "common".equals(module)) {
                continue;
            }
            boolean present = enums.stream()
                    .anyMatch(javaClass -> javaClass.getPackageName().startsWith("com.eaio." + module));
            if (!present) {
                missing.add("模块 " + module + " 缺少 *ErrorCode 枚举（P1-1 册 A2：首版即建，不得借用通用段）");
            }
        }
        return missing;
    }

    private static String moduleOf(String packageName) {
        String[] parts = packageName.split("\\.");
        return parts.length >= 3 && "com".equals(parts[0]) && "eaio".equals(parts[1]) ? parts[2] : null;
    }

    private static boolean isInsideSegment(int code, int segmentStart) {
        return code >= segmentStart && code < segmentStart + ErrorCode.MODULE_CODE_SEGMENT;
    }

    private static final List<String> PERMITTED_PLATFORM_DEPENDENCIES = List.of("common", "common::api");

    private static List<String> allowedDependencyViolations(List<String> allowed) {
        return allowed.stream()
                .filter(target -> !PERMITTED_PLATFORM_DEPENDENCIES.contains(target))
                .toList();
    }

    private static List<String> allowedDependenciesOf(String packageName) {
        try {
            Class<?> packageInfo = Class.forName(packageName + ".package-info");
            org.springframework.modulith.ApplicationModule annotation =
                    packageInfo.getPackage().getAnnotation(org.springframework.modulith.ApplicationModule.class);
            return annotation == null ? List.of() : List.of(annotation.allowedDependencies());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("读不到 " + packageName + " 的 package-info（模块侧登记缺失）", e);
        }
    }

    private static boolean ruleViolated(ArchRule rule, Class<?> control) {
        try {
            rule.check(new ClassFileImporter().importClasses(control));
            return false;
        } catch (AssertionError expected) {
            return true;
        }
    }

    static class WebDependencyProbe {

        org.springframework.web.util.UriUtils dependency;
    }

    private static String packageInfoOf(String packageName) {
        Resource[] found = resources("classpath*:" + packageName.replace('.', '/') + "/package-info.class");
        return found.length == 0 ? "" : read(found[0]);
    }

    private static String read(Resource resource) {
        try (var in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Resource[] resources(String pattern) {
        try {
            return new PathMatchingResourcePatternResolver().getResources(pattern);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String describe(JavaPackage javaPackage) {
        return javaPackage.getName();
    }
}
