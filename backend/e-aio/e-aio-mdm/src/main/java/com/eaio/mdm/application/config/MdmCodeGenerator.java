package com.eaio.mdm.application.config;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.domain.config.MdCodeRule;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCodeRuleMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCodeSequenceMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdTypeMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class MdmCodeGenerator {

    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final Pattern MANUAL_CODE = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_.-]{0,63}$");
    private static final int MAX_RETRIES = 3;
    private static final String STATUS_ENABLED = "ENABLED";

    private final MdTypeMapper typeMapper;
    private final MdCodeRuleMapper codeRuleMapper;
    private final MdCodeSequenceMapper sequenceMapper;
    private final IdGenerator idGenerator;

    public MdmCodeGenerator(MdTypeMapper typeMapper, MdCodeRuleMapper codeRuleMapper,
            MdCodeSequenceMapper sequenceMapper, IdGenerator idGenerator) {
        this.typeMapper = typeMapper;
        this.codeRuleMapper = codeRuleMapper;
        this.sequenceMapper = sequenceMapper;
        this.idGenerator = idGenerator;
    }

    public String allocate(String typeCode, String requestedCode, LocalDate date, Predicate<String> duplicate) {
        String code = typeCode == null ? null : typeCode.trim();
        MdType type = code == null ? null : typeMapper.selectOne(
                new LambdaQueryWrapper<MdType>().eq(MdType::getCode, code));
        if (type == null) {
            throw new BusinessException(MdmErrorCode.MDM_TYPE_NOT_FOUND);
        }
        MdCodeRule rule = codeRuleMapper.selectOne(new LambdaQueryWrapper<MdCodeRule>()
                .eq(MdCodeRule::getTypeId, type.getId()));
        LocalDate day = date == null ? LocalDate.now(ZONE) : date;
        String requested = requestedCode == null ? null : requestedCode.trim();
        if (requested != null && !requested.isEmpty()) {
            if (rule == null) {
                if (Boolean.TRUE.equals(type.getCodeRuleEnabled())) {
                    throw new BusinessException(MdmErrorCode.MDM_CODE_RULE_NOT_FOUND);
                }
            } else if (!Boolean.TRUE.equals(rule.getAllowManual())) {
                throw new BusinessException(MdmErrorCode.MDM_CODE_MANUAL_NOT_ALLOWED);
            }
            if (!MANUAL_CODE.matcher(requested).matches()) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "编码格式非法");
            }
            if (duplicate != null && duplicate.test(requested)) {
                throw new BusinessException(MdmErrorCode.MDM_CODE_DUPLICATE);
            }
            return requested;
        }
        if (!Boolean.TRUE.equals(type.getCodeRuleEnabled()) || rule == null
                || !STATUS_ENABLED.equals(rule.getStatus())) {
            throw new BusinessException(MdmErrorCode.MDM_CODE_RULE_NOT_FOUND);
        }
        MdCodeRuleTemplate.ParsedRule parsed = MdCodeRuleTemplate.parse(rule.getPattern(), rule.getPrefix(),
                rule.getSeqLength() == null ? 0 : rule.getSeqLength());
        String periodKey = MdCodeRuleTemplate.periodKey(parsed, day);
        long ruleId = rule.getId();
        long seqStart = rule.getSeqStart() == null ? 1L : rule.getSeqStart();
        int seqStep = rule.getSeqStep() == null ? 1 : rule.getSeqStep();
        return allocateWithRetry(parsed, day, () -> sequenceMapper.nextValue(idGenerator.nextId(), ruleId, periodKey,
                seqStart, seqStep), duplicate);
    }

    static String allocateWithRetry(MdCodeRuleTemplate.ParsedRule rule, LocalDate date,
            LongSupplier sequenceSupplier, Predicate<String> duplicate) {
        long max = 1;
        for (int i = 0; i < rule.seqLength(); i++) {
            max *= 10;
        }
        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            Long value = sequenceSupplier.getAsLong();
            if (value == null || value < 1 || value >= max) {
                throw new BusinessException(MdmErrorCode.MDM_CODE_GENERATE_FAILED);
            }
            String code = MdCodeRuleTemplate.render(rule, date, value);
            if (duplicate == null || !duplicate.test(code)) {
                return code;
            }
        }
        throw new BusinessException(MdmErrorCode.MDM_CODE_GENERATE_FAILED);
    }
}
