package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdVisibility;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.MasterDataCreateCmd;
import com.eaio.mdm.api.dto.MasterDataDTO;
import com.eaio.mdm.api.dto.MasterDataHistoryDTO;
import com.eaio.mdm.api.dto.MasterDataQuery;
import com.eaio.mdm.application.instance.MdmInstanceService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class MdmInstanceQueryIT extends IntegrationTestBase {

    @Autowired
    private MdmInstanceService instanceService;

    @Autowired
    private DataSource dataSource;

    @Test
    @DisplayName("实例分页支持组合过滤、分类子树、属性过滤与白名单排序")
    void pageFiltersAndRejectsInvalidInput() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        String suffix = Long.toString(System.nanoTime());
        long parentId = 800_000_000_000L + (Math.abs(suffix.hashCode()) % 100_000L);
        long childId = parentId + 1;
        jdbc.update("insert into eaio_mdm.md_category(id, type_id, type_code, parent_id, code, name, path)"
                + " values (?, 1, 'material', null, ?, '父分类', ?)", parentId, "p" + suffix,
                "/" + parentId + "/");
        jdbc.update("insert into eaio_mdm.md_category(id, type_id, type_code, parent_id, code, name, path)"
                + " values (?, 1, 'material', ?, ?, '子分类', ?)", childId, parentId, "c" + suffix,
                "/" + parentId + "/" + childId + "/");
        String code = "Q" + suffix;
        String name = "查询%_" + suffix;
        String brand = "Brand" + suffix;
        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put("spec", "规格A");
        attrs.put("unit", "个");
        attrs.put("brand", brand);
        attrs.put("barcode", "BC" + suffix);
        MasterDataDTO created = create(code, name, childId, attrs);
        create("Q" + suffix + "B", "其他物料" + suffix, null, Map.of("spec", "规格B", "unit", "个"));

        MasterDataQuery byCategory = new MasterDataQuery("material", null, null, parentId, null, null,
                null, null, 1, 20);
        PageResult<MasterDataDTO> categoryPage = withTenant(null, () -> instanceService.getPage(byCategory));
        assertThat(categoryPage.getRecords()).extracting(MasterDataDTO::code).contains(code)
                .doesNotContain("Q" + suffix + "B");

        MasterDataQuery byKeyword = new MasterDataQuery("material", null, "查询%_" + suffix, null, null,
                null, "code", "ASC", 1, 20);
        PageResult<MasterDataDTO> keywordPage = withTenant(null, () -> instanceService.getPage(byKeyword));
        assertThat(keywordPage.getRecords()).extracting(MasterDataDTO::code).containsExactly(code);

        Map<String, String> attrFilters = new LinkedHashMap<>();
        attrFilters.put("brand", brand);
        attrFilters.put("barcode", "bc" + suffix);
        MasterDataQuery byAttrs = new MasterDataQuery("material", null, null, null, null, attrFilters,
                "name", "DESC", 1, 200);
        PageResult<MasterDataDTO> attrPage = withTenant(null, () -> instanceService.getPage(byAttrs));
        assertThat(attrPage.getRecords()).extracting(MasterDataDTO::id).contains(created.id());

        MasterDataQuery byStatus = new MasterDataQuery("material", code, null, null, MdInstanceStatus.DRAFT,
                null, null, null, 1, 20);
        assertThat(withTenant(null, () -> instanceService.getPage(byStatus)).getRecords())
                .extracting(MasterDataDTO::code).containsExactly(code);
    }

    @Test
    @DisplayName("非法属性过滤键、非法排序与超限分页返回业务错误")
    void pageRejectsInvalidFilterSortAndPageSize() {
        String suffix = Long.toString(System.nanoTime());
        Map<String, String> unknown = Map.of("nope", "x");
        MasterDataQuery badAttr = new MasterDataQuery("material", null, null, null, null, unknown, null,
                null, 1, 20);
        assertThatThrownBy(() -> withTenant(null, () -> instanceService.getPage(badAttr)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(MdmErrorCode.MDM_ATTRIBUTE_UNKNOWN.getCode()));
        Map<String, String> tooMany = new LinkedHashMap<>();
        for (int i = 0; i < 6; i++) {
            tooMany.put("a" + i, "v");
        }
        MasterDataQuery manyAttrs = new MasterDataQuery("material", null, null, null, null, tooMany, null,
                null, 1, 20);
        assertThatThrownBy(() -> withTenant(null, () -> instanceService.getPage(manyAttrs)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode())
                                .isEqualTo(MdmErrorCode.MDM_INSTANCE_VALIDATION_FAILED.getCode()));
        MasterDataQuery badSort = new MasterDataQuery("material", null, null, null, null, null,
                "created_at;drop", null, 1, 20);
        assertThatThrownBy(() -> withTenant(null, () -> instanceService.getPage(badSort)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.PARAM_INVALID.getCode()));
        MasterDataQuery tooLarge = new MasterDataQuery("material", null, null, null, null, null,
                null, null, 1, 201);
        assertThatThrownBy(() -> withTenant(null, () -> instanceService.getPage(tooLarge)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.PARAM_INVALID.getCode()));
        MasterDataQuery badDir = new MasterDataQuery("material", null, null, null, null, null,
                "code", "SIDEWAYS", 1, 20);
        assertThatThrownBy(() -> withTenant(null, () -> instanceService.getPage(badDir)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.PARAM_INVALID.getCode()));
        assertThat(suffix).isNotEmpty();
    }

    @Test
    @DisplayName("实例详情历史返回最近变更日志并支持不可见/不存在拒绝")
    void historyReturnsLatestChangeLogs() {
        String suffix = Long.toString(System.nanoTime());
        MasterDataDTO created = create("H" + suffix, "历史物料" + suffix, null,
                Map.of("spec", "规格", "unit", "个"));
        List<MasterDataHistoryDTO> history = withTenant(null, () -> instanceService.history(created.id()));
        assertThat(history).hasSize(1);
        MasterDataHistoryDTO first = history.get(0);
        assertThat(first.instanceId()).isEqualTo(created.id());
        assertThat(first.changeType()).isEqualTo("CREATE");
        assertThat(first.operatorId()).isEqualTo(1L);
        assertThat(first.after()).containsEntry("code", "H" + suffix).containsEntry("name", "历史物料" + suffix);
        assertThatThrownBy(() -> withTenant(null, () -> instanceService.history(-1L)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(MdmErrorCode.MDM_INSTANCE_NOT_FOUND.getCode()));
    }

    private MasterDataDTO create(String code, String name, Long categoryId, Map<String, Object> attrs) {
        return withTenant(1L, () -> instanceService.create(new MasterDataCreateCmd("material", code, name,
                categoryId, MdVisibility.ORG, new LinkedHashMap<>(attrs), "it")));
    }

    private <T> T withTenant(Long orgId, java.util.function.Supplier<T> action) {
        TenantContextHolder.set(new TenantContext(1L, "admin", orgId, "/", true, "it", 0));
        try {
            return action.get();
        } finally {
            TenantContextHolder.clear();
        }
    }
}
