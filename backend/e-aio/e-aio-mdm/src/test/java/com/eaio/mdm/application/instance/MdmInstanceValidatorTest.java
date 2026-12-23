package com.eaio.mdm.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.eaio.common.exception.BusinessException;
import com.eaio.mdm.api.MdAttrDataType;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.domain.config.MdAttribute;
import org.junit.jupiter.api.Test;

class MdmInstanceValidatorTest {

    @Test
    void normalizesUniqueValuesAndNames() {
        assertThat(MdmInstanceValidator.normalizeUniqueValue(MdAttrDataType.STRING, "  A   b ")).isEqualTo("a b");
        assertThat(MdmInstanceValidator.normalizeUniqueValue(MdAttrDataType.NUMBER, "0010")).isEqualTo("10");
        assertThat(MdmInstanceValidator.normalizeUniqueValue(MdAttrDataType.DECIMAL, "1.500")).isEqualTo("1.5");
        assertThat(MdmInstanceValidator.normalizeName("  Supplier-A (北京) ")).isEqualTo("suppliera北京");
    }

    @Test
    void collectsAllValidationErrors() {
        List<MdAttribute> definitions = List.of(
                attr("req", "STRING", true, Map.of()),
                attr("num", "NUMBER", false, Map.of("min", 1, "max", 10)),
                attr("ref", "REF", false, Map.of("refTypeCode", "brand")));
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("num", "abc");
        input.put("ref", "99");
        input.put("unknown", "x");
        assertThatThrownBy(() -> MdmInstanceValidator.validate(definitions, input, (type, id) -> false, true))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getCode()).isEqualTo(MdmErrorCode.MDM_INSTANCE_VALIDATION_FAILED.getCode());
                    @SuppressWarnings("unchecked")
                    List<Map<String, Object>> errors = (List<Map<String, Object>>) e.getData();
                    assertThat(errors).extracting(item -> item.get("attrCode"))
                            .containsExactly("unknown", "req", "num", "ref");
                });
    }

    @Test
    void appliesDefaultsAndParsesTypes() {
        List<MdAttribute> definitions = List.of(
                attr("qty", "NUMBER", true, Map.of("min", 0, "max", 100)),
                attr("flag", "BOOL", false, Map.of()),
                attr("day", "DATE", false, Map.of()),
                attr("payload", "JSON", false, Map.of()));
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("qty", "5");
        input.put("flag", "true");
        input.put("day", "2026-01-02");
        input.put("payload", "{\"a\":1}");
        Map<String, Object> result = MdmInstanceValidator.validate(definitions, input, null, true);
        assertThat(result.get("qty")).isEqualTo(5L);
        assertThat(result.get("flag")).isEqualTo(true);
        assertThat(result.get("day")).isEqualTo("2026-01-02");
        assertThat(result.get("payload")).isEqualTo(Map.of("a", 1));
    }

    @Test
    void masksSensitiveAttributes() {
        MdAttribute secret = attr("secret", "STRING", false, Map.of());
        secret.setSensitive(true);
        MdAttribute open = attr("open", "STRING", false, Map.of());
        Map<String, Object> masked = MdmInstanceValidator.mask(
                Map.of("secret", "s3cr3t", "open", "ok"), List.of(secret, open));
        assertThat(masked).containsEntry("secret", MdmInstanceValidator.MASK).containsEntry("open", "ok");
    }

    private MdAttribute attr(String code, String dataType, boolean required, Map<String, Object> validation) {
        MdAttribute attribute = new MdAttribute();
        attribute.setAttrCode(code);
        attribute.setDataType(dataType);
        attribute.setRequired(required);
        attribute.setUniqueFlag(false);
        attribute.setStatus("ENABLED");
        attribute.setValidation(validation.isEmpty() ? null
                : com.eaio.common.json.JsonUtils.toJson(validation));
        return attribute;
    }
}
