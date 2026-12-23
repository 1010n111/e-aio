package com.eaio.mdm.application.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.Map;

import com.eaio.common.api.ErrorCode;
import com.eaio.common.exception.BusinessException;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.domain.config.MdAttribute;
import org.junit.jupiter.api.Test;

class MdmQueryRulesTest {

    @Test
    void pageSizeDefaultsAndRejectsOverLimit() {
        assertThat(MdmQueryRules.pageSize(null)).isEqualTo(20);
        assertThat(MdmQueryRules.pageSize(0)).isEqualTo(20);
        assertThat(MdmQueryRules.pageSize(200)).isEqualTo(200);
        assertThatThrownBy(() -> MdmQueryRules.pageSize(201))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.PARAM_INVALID.getCode()));
    }

    @Test
    void sortWhitelistAndDirection() {
        assertThat(MdmQueryRules.sortBy(null)).isEqualTo("updated_at");
        assertThat(MdmQueryRules.sortBy(" code ")).isEqualTo("code");
        assertThat(MdmQueryRules.ascending("asc")).isTrue();
        assertThat(MdmQueryRules.ascending("DESC")).isFalse();
        assertThat(MdmQueryRules.ascending(null)).isFalse();
        assertThatThrownBy(() -> MdmQueryRules.sortBy("updated_at; drop table"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.PARAM_INVALID.getCode()));
        assertThatThrownBy(() -> MdmQueryRules.ascending("sideways"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.PARAM_INVALID.getCode()));
    }

    @Test
    void escapesLikeWildcards() {
        assertThat(MdmQueryRules.escapeLike("50%_off\\x")).isEqualTo("50\\%\\_off\\\\x");
    }

    @Test
    void attrFiltersCheckCountTypeAndEnabledKeys() {
        MdAttribute enabled = new MdAttribute();
        enabled.setAttrCode("color");
        Map<String, MdAttribute> defs = Map.of("color", enabled);
        MdmQueryRules.validateAttrFilters(Map.of("color", "red"), defs);
        assertThatThrownBy(() -> MdmQueryRules.validateAttrFilters(Map.of("nope", "x"), defs))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(MdmErrorCode.MDM_ATTRIBUTE_UNKNOWN.getCode()));
        assertThatThrownBy(() -> MdmQueryRules.validateAttrFilters(Map.of("color", "red"), null))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.PARAM_INVALID.getCode()));
        Map<String, String> tooMany = new LinkedHashMap<>();
        for (int i = 0; i < 6; i++) {
            tooMany.put("a" + i, "v");
        }
        assertThatThrownBy(() -> MdmQueryRules.validateAttrFilters(tooMany, defs))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode())
                                .isEqualTo(MdmErrorCode.MDM_INSTANCE_VALIDATION_FAILED.getCode()));
    }
}
