package com.eaio.mdm.application.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import com.eaio.common.exception.BusinessException;
import com.eaio.mdm.api.MdAttrDataType;
import com.eaio.mdm.api.MdmErrorCode;
import org.junit.jupiter.api.Test;

class MdmAttributeValidatorTest {

    @Test
    void acceptsValidDefinitionsAndDefaultValues() {
        Map<String, Object> stringRules = Map.of("regex", "^[A-Z]+$", "minLength", 1, "maxLength", 8);
        assertThatCode(() -> MdmAttributeValidator.validateDefinition(MdAttrDataType.STRING, stringRules))
                .doesNotThrowAnyException();
        assertThatCode(() -> MdmAttributeValidator.validateDefaultValue(MdAttrDataType.STRING, stringRules, "AB"))
                .doesNotThrowAnyException();

        Map<String, Object> decimalRules = Map.of("min", 1, "max", 100, "scale", 2);
        assertThatCode(() -> MdmAttributeValidator.validateDefinition(MdAttrDataType.DECIMAL, decimalRules))
                .doesNotThrowAnyException();
        assertThatCode(() -> MdmAttributeValidator.validateDefaultValue(MdAttrDataType.DECIMAL, decimalRules, "12.34"))
                .doesNotThrowAnyException();

        Map<String, Object> enumRules = Map.of("enumValues", List.of("A", "B"));
        assertThatCode(() -> MdmAttributeValidator.validateDefaultValue(MdAttrDataType.ENUM, enumRules, "A"))
                .doesNotThrowAnyException();
        assertThatCode(() -> MdmAttributeValidator.validateDefaultValue(MdAttrDataType.JSON, Map.of(), "{\"a\":1}"))
                .doesNotThrowAnyException();
        assertThatCode(() -> MdmAttributeValidator.validateDefaultValue(MdAttrDataType.JSON, Map.of(), "[1,2]"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsInvalidDefinitions() {
        assertThatThrownBy(() -> MdmAttributeValidator.validateDefinition(MdAttrDataType.STRING,
                Map.of("unknown", 1))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> MdmAttributeValidator.validateDefinition(MdAttrDataType.NUMBER,
                Map.of("min", 10, "max", 1))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> MdmAttributeValidator.validateDefinition(MdAttrDataType.DECIMAL,
                Map.of("scale", 7))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> MdmAttributeValidator.validateDefinition(MdAttrDataType.ENUM,
                Map.of("enumValues", List.of("A", "A")))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> MdmAttributeValidator.validateDefinition(MdAttrDataType.REF,
                Map.of())).isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsInvalidDefaultValues() {
        assertThatThrownBy(() -> MdmAttributeValidator.validateDefaultValue(MdAttrDataType.DECIMAL,
                Map.of("scale", 2), "1.234"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(MdmErrorCode.MDM_ATTRIBUTE_VALUE_INVALID.getCode());
        assertThatThrownBy(() -> MdmAttributeValidator.validateDefaultValue(MdAttrDataType.DATE,
                Map.of(), "2026/12/23")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> MdmAttributeValidator.validateDefaultValue(MdAttrDataType.ENUM,
                Map.of("enumValues", List.of("A")), "C")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> MdmAttributeValidator.validateDefaultValue(MdAttrDataType.JSON,
                Map.of(), "\"text\"")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> MdmAttributeValidator.validateDefaultValue(MdAttrDataType.JSON,
                Map.of(), "{")).isInstanceOf(BusinessException.class);
    }
}
