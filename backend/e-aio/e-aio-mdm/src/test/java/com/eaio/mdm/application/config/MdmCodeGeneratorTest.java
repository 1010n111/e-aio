package com.eaio.mdm.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

import com.eaio.common.api.ErrorCode;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.domain.config.MdCodeRule;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCodeRuleMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCodeSequenceMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdTypeMapper;
import org.junit.jupiter.api.Test;

class MdmCodeGeneratorTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 21);

    private final MdTypeMapper typeMapper = mock(MdTypeMapper.class);
    private final MdCodeRuleMapper codeRuleMapper = mock(MdCodeRuleMapper.class);
    private final MdCodeSequenceMapper sequenceMapper = mock(MdCodeSequenceMapper.class);
    private final IdGenerator idGenerator = mock(IdGenerator.class);
    private final MdmCodeGenerator generator = new MdmCodeGenerator(typeMapper, codeRuleMapper, sequenceMapper,
            idGenerator);

    @Test
    void allocatesAutoCodeFromSequence() {
        MdType type = type(true);
        MdCodeRule rule = rule("MAT-{YYYYMM}-{SEQ:4}", null, true);
        when(typeMapper.selectOne(any())).thenReturn(type);
        when(codeRuleMapper.selectOne(any())).thenReturn(rule);
        when(idGenerator.nextId()).thenReturn(99L);
        when(sequenceMapper.nextValue(eq(99L), eq(10L), eq("202612"), eq(1L), eq(1))).thenReturn(1L);

        assertThat(generator.allocate("material", null, DAY, code -> false)).isEqualTo("MAT-202612-0001");
    }

    @Test
    void resetsContiguousCodesAcrossPeriodBoundary() {
        MdType type = type(true);
        MdCodeRule rule = rule("MAT-{YYYYMM}-{SEQ:4}", null, true);
        when(typeMapper.selectOne(any())).thenReturn(type);
        when(codeRuleMapper.selectOne(any())).thenReturn(rule);
        when(idGenerator.nextId()).thenReturn(99L);
        when(sequenceMapper.nextValue(anyLong(), eq(10L), eq("202612"), eq(1L), eq(1))).thenReturn(1L);
        when(sequenceMapper.nextValue(anyLong(), eq(10L), eq("202701"), eq(1L), eq(1))).thenReturn(1L);

        assertThat(generator.allocate("material", null, LocalDate.of(2026, 12, 31), code -> false))
                .isEqualTo("MAT-202612-0001");
        assertThat(generator.allocate("material", null, LocalDate.of(2027, 1, 1), code -> false))
                .isEqualTo("MAT-202701-0001");
    }

    @Test
    void rejectsAutoCodeWithoutEnabledRule() {
        when(typeMapper.selectOne(any())).thenReturn(type(true));
        when(codeRuleMapper.selectOne(any())).thenReturn(null);
        assertCode(() -> generator.allocate("material", null, DAY, code -> false),
                MdmErrorCode.MDM_CODE_RULE_NOT_FOUND);
    }

    @Test
    void rejectsManualCodeWhenNotAllowed() {
        when(typeMapper.selectOne(any())).thenReturn(type(true));
        when(codeRuleMapper.selectOne(any())).thenReturn(rule("MAT-{SEQ:4}", null, false));
        assertCode(() -> generator.allocate("material", "OLD-1", DAY, code -> false),
                MdmErrorCode.MDM_CODE_MANUAL_NOT_ALLOWED);
    }

    @Test
    void rejectsDuplicateManualCode() {
        when(typeMapper.selectOne(any())).thenReturn(type(true));
        when(codeRuleMapper.selectOne(any())).thenReturn(rule("MAT-{SEQ:4}", null, true));
        assertCode(() -> generator.allocate("material", "MAT-OLD", DAY, code -> true),
                MdmErrorCode.MDM_CODE_DUPLICATE);
        assertThatThrownBy(() -> generator.allocate("material", "bad code!", DAY, code -> false))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(ErrorCode.PARAM_INVALID.getCode());
    }

    @Test
    void acceptsManualCodeOnManualOnlyType() {
        when(typeMapper.selectOne(any())).thenReturn(type(false));
        when(codeRuleMapper.selectOne(any())).thenReturn(null);
        assertThat(generator.allocate("account_subject", " 1001 ", DAY, code -> false)).isEqualTo("1001");
    }

    @Test
    void retriesAutoGenerationUpToThreeTimesOnCollision() {
        MdCodeRuleTemplate.ParsedRule parsed = MdCodeRuleTemplate.parse("MAT-{SEQ:4}", null, 4);
        AtomicLong seq = new AtomicLong(1);
        Predicate<String> taken = code -> !code.endsWith("0004");
        String code = MdmCodeGenerator.allocateWithRetry(parsed, DAY, seq::getAndIncrement, taken);
        assertThat(code).isEqualTo("MAT-0004");
        assertThat(seq.get()).isEqualTo(5);

        AtomicLong exhausted = new AtomicLong(1);
        assertCode(() -> MdmCodeGenerator.allocateWithRetry(parsed, DAY, exhausted::getAndIncrement,
                ignored -> true), MdmErrorCode.MDM_CODE_GENERATE_FAILED);
        assertThat(exhausted.get()).isEqualTo(5);
    }

    @Test
    void rejectsSequenceOverflow() {
        MdCodeRuleTemplate.ParsedRule parsed = MdCodeRuleTemplate.parse("MAT-{SEQ:2}", null, 2);
        assertCode(() -> MdmCodeGenerator.allocateWithRetry(parsed, DAY, () -> 100L, code -> false),
                MdmErrorCode.MDM_CODE_GENERATE_FAILED);
    }

    private static MdType type(boolean codeRuleEnabled) {
        MdType type = new MdType();
        type.setId(1L);
        type.setCode("material");
        type.setCodeRuleEnabled(codeRuleEnabled);
        type.setStatus("ENABLED");
        return type;
    }

    private static MdCodeRule rule(String pattern, String prefix, boolean allowManual) {
        MdCodeRule rule = new MdCodeRule();
        rule.setId(10L);
        rule.setTypeId(1L);
        rule.setTypeCode("material");
        rule.setPattern(pattern);
        rule.setPrefix(prefix);
        rule.setSeqLength(4);
        rule.setSeqStart(1L);
        rule.setSeqStep(1);
        rule.setAllowManual(allowManual);
        rule.setStatus("ENABLED");
        return rule;
    }

    private static void assertCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable callable,
            MdmErrorCode expected) {
        assertThatThrownBy(callable)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(expected.getCode());
    }
}
