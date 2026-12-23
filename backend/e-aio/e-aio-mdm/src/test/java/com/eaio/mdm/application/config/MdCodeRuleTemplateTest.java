package com.eaio.mdm.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

import com.eaio.common.exception.BusinessException;
import com.eaio.mdm.api.MdmErrorCode;
import org.junit.jupiter.api.Test;

class MdCodeRuleTemplateTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 21);

    @Test
    void rendersBuiltinPattern() {
        MdCodeRuleTemplate.ParsedRule rule = MdCodeRuleTemplate.parse("MAT-{YYYYMM}-{SEQ:4}", null, 4);
        assertThat(rule.dateFormat()).isEqualTo("YYYYMM");
        assertThat(rule.seqLength()).isEqualTo(4);
        assertThat(MdCodeRuleTemplate.periodKey(rule, DAY)).isEqualTo("202612");
        assertThat(MdCodeRuleTemplate.render(rule, DAY, 1)).isEqualTo("MAT-202612-0001");
        assertThat(MdCodeRuleTemplate.render(rule, DAY, 42)).isEqualTo("MAT-202612-0042");
    }

    @Test
    void rendersPrefixDateSeqVariants() {
        MdCodeRuleTemplate.ParsedRule year = MdCodeRuleTemplate.parse("{PREFIX}{YYYY}{SEQ:5}", "CUS", 5);
        assertThat(year.dateFormat()).isEqualTo("YYYY");
        assertThat(MdCodeRuleTemplate.periodKey(year, DAY)).isEqualTo("2026");
        assertThat(MdCodeRuleTemplate.render(year, DAY, 1)).isEqualTo("CUS202600001");

        MdCodeRuleTemplate.ParsedRule day = MdCodeRuleTemplate.parse("{PREFIX}-{YYYYMMDD}-{SEQ:2}", "X", 2);
        assertThat(day.dateFormat()).isEqualTo("YYYYMMDD");
        assertThat(MdCodeRuleTemplate.periodKey(day, DAY)).isEqualTo("20261221");
        assertThat(MdCodeRuleTemplate.render(day, DAY, 7)).isEqualTo("X-20261221-07");

        MdCodeRuleTemplate.ParsedRule none = MdCodeRuleTemplate.parse("INV-{SEQ:3}", null, 3);
        assertThat(none.dateFormat()).isEqualTo("NONE");
        assertThat(MdCodeRuleTemplate.periodKey(none, DAY)).isEqualTo("NONE");
        assertThat(MdCodeRuleTemplate.render(none, DAY, 2)).isEqualTo("INV-002");
    }

    @Test
    void periodKeySwitchesAcrossDateBoundary() {
        MdCodeRuleTemplate.ParsedRule month = MdCodeRuleTemplate.parse("M{YYYYMM}{SEQ:4}", null, 4);
        assertThat(MdCodeRuleTemplate.periodKey(month, LocalDate.of(2026, 12, 31))).isEqualTo("202612");
        assertThat(MdCodeRuleTemplate.periodKey(month, LocalDate.of(2027, 1, 1))).isEqualTo("202701");

        MdCodeRuleTemplate.ParsedRule day = MdCodeRuleTemplate.parse("D{YYYYMMDD}{SEQ:4}", null, 4);
        assertThat(MdCodeRuleTemplate.periodKey(day, LocalDate.of(2026, 12, 31))).isEqualTo("20261231");
        assertThat(MdCodeRuleTemplate.periodKey(day, LocalDate.of(2027, 1, 1))).isEqualTo("20270101");
    }

    @Test
    void rejectsInvalidTemplates() {
        assertInvalid("MAT-{YYYYMM}", null, 4);
        assertInvalid("MAT-{SEQ:4}{SEQ:4}", null, 4);
        assertInvalid("MAT-{SEQ:0}", null, 1);
        assertInvalid("MAT-{SEQ:13}", null, 12);
        assertInvalid("mat-{SEQ:4}", null, 4);
        assertInvalid("{FOO}-{SEQ:4}", null, 4);
        assertInvalid("{YYYY}{YYYYMM}-{SEQ:4}", null, 4);
        assertInvalid("MAT-{SEQ:4", null, 4);
        assertInvalid("MAT-{SEQ:4}}", null, 4);
        assertInvalid("MAT-{SEQ:4}", "a".repeat(1), 4);
        assertInvalid("MAT-{SEQ:4}", "toolongprefix1234567", 4);
        assertInvalid("{PREFIX}-{SEQ:4}", null, 4);
        assertInvalid("{PREFIX}-{SEQ:4}", "BAD!", 4);
        assertInvalid("A".repeat(50) + "{YYYYMMDD}{SEQ:12}", null, 12);
        assertInvalid("MAT-{SEQ:4}", null, 3);
    }

    @Test
    void acceptsExactMaximumLength() {
        String pattern = "A".repeat(28) + "{PREFIX}{YYYYMMDD}{SEQ:12}";
        MdCodeRuleTemplate.ParsedRule rule = MdCodeRuleTemplate.parse(pattern, "ABCDEFGHIJKLMNOP", 12);
        assertThat(MdCodeRuleTemplate.render(rule, DAY, 1))
                .isEqualTo("A".repeat(28) + "ABCDEFGHIJKLMNOP" + "20261221" + "000000000001");
    }

    private static void assertInvalid(String pattern, String prefix, int seqLength) {
        assertThatThrownBy(() -> MdCodeRuleTemplate.parse(pattern, prefix, seqLength))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(MdmErrorCode.MDM_CODE_RULE_INVALID.getCode());
    }
}
