package com.eaio.audit.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AuditHashFieldsTest {

    @Test
    void nullMapNormalizesToEmpty() {
        assertThat(AuditHashFields.normalizeMap(null)).isEmpty();
    }
}
