package com.eaio.mdm.application.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

class MdmUsageCheckTest {

    @SuppressWarnings("unchecked")
    private MdmUsageCheck usageCheck(JdbcTemplate jdbcTemplate) {
        ObjectProvider<DataSource> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        MdmUsageCheck check = new MdmUsageCheck(provider);
        ReflectionTestUtils.setField(check, "jdbcTemplate", jdbcTemplate);
        return check;
    }

    private List<String> stubCounts(JdbcTemplate jdbcTemplate, Function<String, Long> countBySql) {
        when(jdbcTemplate.queryForObject(anyString(), eq(String.class), any(Object[].class)))
                .thenReturn("eaio_mdm.md_instance");
        List<String> sqls = new ArrayList<>();
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenAnswer(inv -> {
            String sql = inv.getArgument(0);
            sqls.add(sql);
            return countBySql.apply(sql);
        });
        return sqls;
    }

    @Test
    void typeHasInstancesCountsSoftDeletedAndMergedRows() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        List<String> sqls = stubCounts(jdbcTemplate, sql -> 1L);

        assertThat(usageCheck(jdbcTemplate).typeHasInstances(5L)).isTrue();
        assertThat(sqls).anySatisfy(sql -> {
            assertThat(sql).contains("from eaio_mdm.md_instance where type_id = ?");
            assertThat(sql).doesNotContain("deleted = false");
        });
    }

    @Test
    void attributeHasInstancesIgnoresSoftDeletedAndNullValues() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        List<String> sqls = stubCounts(jdbcTemplate, sql -> 1L);

        assertThat(usageCheck(jdbcTemplate).attributeHasInstances(5L, "color")).isTrue();
        assertThat(sqls.get(0)).contains("attrs ->> ? is not null").doesNotContain("deleted = false");
    }

    @Test
    void attributeHasInstancesChecksChangeSnapshotsForNonNullValues() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        List<String> sqls = stubCounts(jdbcTemplate,
                sql -> sql.contains("md_change") ? 1L : 0L);

        assertThat(usageCheck(jdbcTemplate).attributeHasInstances(5L, "color")).isTrue();
        assertThat(sqls).anySatisfy(sql -> {
            assertThat(sql).contains("coalesce(before_json ->> ?, after_json ->> ?) is not null");
            assertThat(sql).doesNotContain("deleted = false");
        });
    }
}
