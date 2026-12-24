package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.DuplicateCandidateDTO;
import com.eaio.mdm.api.dto.DuplicateDetectCmd;
import com.eaio.mdm.api.dto.MasterDataCreateCmd;
import com.eaio.mdm.api.dto.MasterDataDTO;
import com.eaio.mdm.api.dto.MasterDataHistoryDTO;
import com.eaio.mdm.api.dto.MasterDataMergeCmd;
import com.eaio.mdm.api.dto.MasterDataMergeResultDTO;
import com.eaio.mdm.application.instance.MdmDedupService;
import com.eaio.mdm.application.instance.MdmInstanceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class MdmMergeIT extends IntegrationTestBase {

    @Autowired
    private MdmInstanceService instanceService;

    @Autowired
    private MdmDedupService dedupService;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void ensureOrg() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("insert into eaio_iam.org_node(id, code, name, node_type, parent_id, path, level,"
                + " lifecycle, created_at, version, deleted)"
                + " values (1, 'IT_ORG_1', '测试组织', 'GROUP', null, '/1/', 0, 'ACTIVE', now(), 0, false)"
                + " on conflict (id) do nothing");
        jdbc.update("insert into eaio_iam.org_node_path(ancestor_id, descendant_id, depth)"
                + " values (1, 1, 0) on conflict (ancestor_id, descendant_id) do nothing");
    }

    @Test
    @DisplayName("直接合并：旧 ID 经别名解析到保留者，变更日志记录 mergedIntoId")
    void directMergeConvergesAliasAndHistory() {
        String suffix = Long.toString(System.nanoTime());
        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put("subject_type", "ASSET");
        attrs.put("direction", "DEBIT");
        MasterDataDTO first = withTenant(null, () -> instanceService.create(new MasterDataCreateCmd(
                "account_subject", "MG" + suffix + "A", "合并科目A" + suffix, null,
                com.eaio.mdm.api.MdVisibility.GLOBAL, attrs, "it")));
        MasterDataDTO second = withTenant(null, () -> instanceService.create(new MasterDataCreateCmd(
                "account_subject", "MG" + suffix + "B", "合并科目B" + suffix, null,
                com.eaio.mdm.api.MdVisibility.GLOBAL, attrs, "it")));
        withTenant(null, () -> instanceService.submit(first.id(), "生效"));
        withTenant(null, () -> instanceService.submit(second.id(), "生效"));

        MasterDataMergeResultDTO result = withTenant(null, () -> instanceService.merge(
                new MasterDataMergeCmd(first.id(), List.of(second.id()), true, "合并重复")));
        assertThat(result.applied()).isTrue();
        assertThat(result.survivorId()).isEqualTo(first.id());
        assertThat(result.aliasMap()).containsEntry(second.id(), first.id());

        MasterDataDTO merged = withTenant(null, () -> instanceService.get(second.id()));
        assertThat(merged.status()).isEqualTo(MdInstanceStatus.MERGED);
        assertThat(merged.mergedIntoId()).isEqualTo(first.id());
        assertThat(withTenant(null, () -> instanceService.getActive(null, "account_subject", second.id())))
                .isPresent().get().extracting(MasterDataDTO::id).isEqualTo(first.id());

        List<MasterDataHistoryDTO> firstHistory = withTenant(null,
                () -> instanceService.history(first.id()));
        assertThat(firstHistory).extracting(MasterDataHistoryDTO::changeType).contains("MERGE");
        List<MasterDataHistoryDTO> secondHistory = withTenant(null,
                () -> instanceService.history(second.id()));
        assertThat(secondHistory.get(0).after()).containsEntry("status", "MERGED");

        assertInvalid(() -> withTenant(null, () -> instanceService.merge(
                new MasterDataMergeCmd(first.id(), List.of(second.id()), false, "再次合并"))),
                MdmErrorCode.MDM_MERGE_ALREADY_MERGED);
        assertInvalid(() -> withTenant(null, () -> instanceService.merge(
                new MasterDataMergeCmd(first.id(), List.of(first.id()), false, "自合并"))),
                MdmErrorCode.MDM_MERGE_SELF);
    }

    @Test
    @DisplayName("查重按关键属性与名称返回候选，排除自身")
    void detectsDuplicateCandidates() {
        String suffix = Long.toString(System.nanoTime());
        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put("spec", "S" + suffix);
        attrs.put("unit", "个");
        MasterDataDTO first = withTenant(1L, () -> instanceService.create(new MasterDataCreateCmd(
                "material", "DD" + suffix + "A", "查重物料" + suffix, null,
                com.eaio.mdm.api.MdVisibility.ORG, attrs, "it")));
        MasterDataDTO second = withTenant(1L, () -> instanceService.create(new MasterDataCreateCmd(
                "material", "DD" + suffix + "B", "查重物料" + suffix + "X", null,
                com.eaio.mdm.api.MdVisibility.ORG, attrs, "it")));

        List<DuplicateCandidateDTO> candidates = withTenant(1L, () -> dedupService.detect(1L,
                new DuplicateDetectCmd("material", null, null, "查重物料" + suffix, attrs, true)));
        assertThat(candidates).extracting(DuplicateCandidateDTO::instanceId)
                .contains(first.id(), second.id());
        assertThat(candidates).filteredOn(item -> item.instanceId().equals(first.id()))
                .extracting(DuplicateCandidateDTO::matchedBy).containsExactly("NAME");
        assertThat(candidates).filteredOn(item -> item.instanceId().equals(second.id()))
                .extracting(DuplicateCandidateDTO::matchedBy).containsExactly("KEYS");

        List<DuplicateCandidateDTO> excludeSelf = withTenant(1L, () -> dedupService.detect(1L,
                new DuplicateDetectCmd("material", first.id(), null, null, null, false)));
        assertThat(excludeSelf).extracting(DuplicateCandidateDTO::instanceId)
                .contains(second.id()).doesNotContain(first.id());
    }

    private void assertInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, MdmErrorCode code) {
        assertThatThrownBy(action).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(e.getCode()).isEqualTo(code.getCode()));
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
