package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.MdCodeRuleDTO;
import com.eaio.mdm.api.dto.MdCodeRuleSaveCmd;
import com.eaio.mdm.application.config.MdmCodeGenerator;
import com.eaio.mdm.application.config.MdmTypeConfigService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class MdmCodeConcurrencyIT extends IntegrationTestBase {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private MdmCodeGenerator codeGenerator;

    @Autowired
    private MdmTypeConfigService configService;

    @Test
    @DisplayName("50 并发同类型取号编码唯一且连续")
    void concurrentAllocationIsUniqueAndContiguous() throws Exception {
        saveMaterialRule("MAT-{YYYYMM}-{SEQ:4}", 1L, 1, true);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("delete from eaio_mdm.md_code_sequence where period_key = '202612'");
        LocalDate day = LocalDate.of(2026, 12, 21);
        int threads = 50;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await(10, TimeUnit.SECONDS);
                    return codeGenerator.allocate("material", null, day, code -> false);
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<String> codes = new ArrayList<>();
            for (Future<String> future : futures) {
                codes.add(future.get(30, TimeUnit.SECONDS));
            }
            assertThat(codes).doesNotHaveDuplicates().hasSize(threads);
            Collections.sort(codes);
            for (int i = 0; i < threads; i++) {
                assertThat(codes.get(i)).isEqualTo("MAT-202612-" + String.format("%04d", i + 1));
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("月周期切换时序列重置并从起始值开始")
    void periodSwitchResetsSequence() {
        saveMaterialRule("MAT-{YYYYMM}-{SEQ:4}", 1L, 1, true);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("delete from eaio_mdm.md_code_sequence where period_key in ('202612', '202701')");
        assertThat(codeGenerator.allocate("material", null, LocalDate.of(2026, 12, 31), code -> false))
                .isEqualTo("MAT-202612-0001");
        assertThat(codeGenerator.allocate("material", null, LocalDate.of(2026, 12, 31), code -> false))
                .isEqualTo("MAT-202612-0002");
        assertThat(codeGenerator.allocate("material", null, LocalDate.of(2027, 1, 1), code -> false))
                .isEqualTo("MAT-202701-0001");
    }

    @Test
    @DisplayName("手工编码重复返回 25023，自动生成撞号重试")
    void manualConflictAndAutoRetry() {
        saveMaterialRule("MAT-{YYYYMM}-{SEQ:4}", 1L, 1, true);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("delete from eaio_mdm.md_code_sequence where period_key = '202612'");
        LocalDate day = LocalDate.of(2026, 12, 21);
        assertThat(codeGenerator.allocate("material", "MAT-MANUAL-1", day, code -> false))
                .isEqualTo("MAT-MANUAL-1");
        assertThatThrownBy(() -> codeGenerator.allocate("material", "MAT-MANUAL-1", day, code -> true))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(MdmErrorCode.MDM_CODE_DUPLICATE.getCode());
        assertThat(codeGenerator.allocate("material", null, day, code -> code.endsWith("0001")))
                .isEqualTo("MAT-202612-0002");
    }

    @Test
    @DisplayName("编码规则保存做模板/参数校验并写强审计")
    void saveRuleValidatesAndAudits() {
        MdCodeRuleDTO current = saveMaterialRule("MAT-{YYYYMM}-{SEQ:4}", 1L, 1, true);
        assertThat(current.pattern()).isEqualTo("MAT-{YYYYMM}-{SEQ:4}");
        assertThat(current.dateFormat()).isEqualTo("YYYYMM");
        assertThat(current.status()).isEqualTo("ENABLED");

        assertInvalid(new MdCodeRuleSaveCmd(current.id(), "material", "MAT-{YYYYMM}", null, null, 4, 1L, 1, true));
        assertInvalid(new MdCodeRuleSaveCmd(current.id(), "material", "MAT-{YYYYMM}-{SEQ:4}", null, null, 4, 0L,
                1, true));
        assertInvalid(new MdCodeRuleSaveCmd(current.id(), "material", "MAT-{YYYYMM}-{SEQ:4}", null, null, 4, 1L,
                0, true));
        assertInvalid(new MdCodeRuleSaveCmd(null, "material", "MAT-{YYYYMM}-{SEQ:4}", null, null, 4, 1L, 1, true));
        assertInvalid(new MdCodeRuleSaveCmd(current.id(), "material", "MAT-{YYYYMM}-{SEQ:4}", null, "YYYY", 4,
                1L, 1, true));
        assertInvalid(new MdCodeRuleSaveCmd(null, "account_subject", "ACC-{SEQ:4}", null, null, 4, 1L, 1, false));

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        Integer auditCount = jdbc.queryForObject(
                "select count(*) from eaio_audit.audit_event where module = 'mdm' and action = 'CONFIG'"
                        + " and object_type = 'mdm_code_rule' and object_id = 'material'"
                        + " and after_value->>'pattern' = 'MAT-{YYYYMM}-{SEQ:4}'",
                Integer.class);
        assertThat(auditCount).isPositive();
    }

    private MdCodeRuleDTO saveMaterialRule(String pattern, long seqStart, int seqStep, boolean allowManual) {
        TenantContextHolder.set(new TenantContext(1L, "admin", 1L, "/", true, "it", 0));
        try {
            MdCodeRuleDTO existing = configService.getCodeRule("material").orElse(null);
            MdCodeRuleSaveCmd cmd = new MdCodeRuleSaveCmd(existing == null ? null : existing.id(), "material",
                    pattern, "MAT", null, 4, seqStart, seqStep, allowManual);
            return configService.saveCodeRule(cmd);
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void assertInvalid(MdCodeRuleSaveCmd cmd) {
        TenantContextHolder.set(new TenantContext(1L, "admin", 1L, "/", true, "it", 0));
        try {
            assertThatThrownBy(() -> configService.saveCodeRule(cmd))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getCode())
                    .isEqualTo(MdmErrorCode.MDM_CODE_RULE_INVALID.getCode());
        } finally {
            TenantContextHolder.clear();
        }
    }
}
