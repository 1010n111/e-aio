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
import com.eaio.mdm.api.MdVisibility;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.MasterDataCreateCmd;
import com.eaio.mdm.api.dto.MasterDataDTO;
import com.eaio.mdm.api.dto.MasterDataHistoryDTO;
import com.eaio.mdm.application.instance.MdmInstanceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class MdmInstanceLifecycleIT extends IntegrationTestBase {

    @Autowired
    private MdmInstanceService instanceService;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void ensureOrgs() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("insert into eaio_iam.org_node(id, code, name, node_type, parent_id, path, level,"
                + " lifecycle, created_at, version, deleted)"
                + " values (1, 'IT_ORG_1', '测试组织', 'GROUP', null, '/1/', 0, 'ACTIVE', now(), 0, false)"
                + " on conflict (id) do nothing");
        jdbc.update("insert into eaio_iam.org_node_path(ancestor_id, descendant_id, depth)"
                + " values (1, 1, 0) on conflict (ancestor_id, descendant_id) do nothing");
        jdbc.update("insert into eaio_iam.org_node(id, code, name, node_type, parent_id, path, level,"
                + " lifecycle, created_at, version, deleted)"
                + " values (999999, 'IT_ORG_999999', '外部测试组织', 'GROUP', null, '/999999/', 0,"
                + " 'ACTIVE', now(), 0, false) on conflict (id) do nothing");
        jdbc.update("insert into eaio_iam.org_node_path(ancestor_id, descendant_id, depth)"
                + " values (999999, 999999, 0) on conflict (ancestor_id, descendant_id) do nothing");
    }

    @Test
    @DisplayName("提交、停用、启用、归档按状态机流转并累计版本与变更日志")
    void lifecycleTransitionsAndHistory() {
        String suffix = Long.toString(System.nanoTime());
        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put("subject_type", "ASSET");
        attrs.put("direction", "DEBIT");
        MasterDataDTO created = withTenant(null, () -> instanceService.create(new MasterDataCreateCmd(
                "account_subject", "AS" + suffix, "科目" + suffix, null, MdVisibility.GLOBAL, attrs, "it")));
        assertThat(created.status()).isEqualTo(MdInstanceStatus.DRAFT);
        assertThat(created.version()).isZero();

        MasterDataDTO submitted = withTenant(null, () -> instanceService.submit(created.id(), "提交生效"));
        assertThat(submitted.status()).isEqualTo(MdInstanceStatus.ACTIVE);
        assertThat(submitted.version()).isEqualTo(1);
        assertThat(submitted.effectiveAt()).isNotNull();

        MasterDataDTO disabled = withTenant(null, () -> instanceService.disable(created.id(), "暂停使用"));
        assertThat(disabled.status()).isEqualTo(MdInstanceStatus.DISABLED);
        assertThat(disabled.version()).isEqualTo(2);

        MasterDataDTO enabled = withTenant(null, () -> instanceService.enable(created.id()));
        assertThat(enabled.status()).isEqualTo(MdInstanceStatus.ACTIVE);
        assertThat(enabled.version()).isEqualTo(3);

        withTenant(null, () -> {
            instanceService.disable(created.id(), "再次停用");
            return null;
        });
        MasterDataDTO archived = withTenant(null, () -> instanceService.archive(created.id(), "退场"));
        assertThat(archived.status()).isEqualTo(MdInstanceStatus.ARCHIVED);
        assertThat(archived.version()).isEqualTo(5);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertThat(jdbc.queryForObject("select archived_at is not null from eaio_mdm.md_instance where id = ?",
                Boolean.class, created.id())).isTrue();

        List<MasterDataHistoryDTO> history = withTenant(null, () -> instanceService.history(created.id()));
        assertThat(history).extracting(MasterDataHistoryDTO::changeType)
                .containsExactly("ARCHIVE", "DISABLE", "ENABLE", "DISABLE", "CREATE", "CREATE");
        assertThat(history.get(0).reason()).isEqualTo("退场");
        assertThat(history.get(0).before()).containsEntry("status", "DISABLED");
        assertThat(history.get(0).after()).containsEntry("status", "ARCHIVED");
        assertThat(history.get(1).before()).containsEntry("status", "ACTIVE");
        assertThat(history.get(1).after()).containsEntry("status", "DISABLED");
        assertThat(history.get(2).before()).containsEntry("status", "DISABLED");
        assertThat(history.get(2).after()).containsEntry("status", "ACTIVE");
        assertThat(history.get(5).before()).isNull();
        assertThat(history.get(5).after()).containsEntry("status", "DRAFT");
        assertThat(history.get(4).before()).isNull();
        assertThat(history.get(4).after()).containsEntry("status", "ACTIVE");

        assertInvalid(() -> withTenant(null, () -> instanceService.submit(created.id(), null)),
                MdmErrorCode.MDM_INSTANCE_STATUS_INVALID);
        assertInvalid(() -> withTenant(null, () -> instanceService.disable(created.id(), null)),
                MdmErrorCode.MDM_INSTANCE_STATUS_INVALID);
        assertInvalid(() -> withTenant(null, () -> instanceService.enable(created.id())),
                MdmErrorCode.MDM_INSTANCE_STATUS_INVALID);
        assertInvalid(() -> withTenant(null, () -> instanceService.archive(created.id(), null)),
                MdmErrorCode.MDM_INSTANCE_STATUS_INVALID);
        assertInvalid(() -> withTenant(null, () -> {
            instanceService.delete(created.id());
            return null;
        }), MdmErrorCode.MDM_INSTANCE_NOT_DELETABLE);
    }

    @Test
    @DisplayName("审批开启的类型提交返回 25091，且状态保持草稿")
    void submitApprovalRequiredRejected() {
        String suffix = Long.toString(System.nanoTime());
        MasterDataDTO created = withTenant(1L, () -> instanceService.create(new MasterDataCreateCmd(
                "material", "AP" + suffix, "审批物料" + suffix, null, MdVisibility.ORG,
                new LinkedHashMap<>(Map.of("spec", "S", "unit", "个")), "it")));
        assertInvalid(() -> withTenant(1L, () -> instanceService.submit(created.id(), "提交")),
                MdmErrorCode.MDM_APPROVAL_UNAVAILABLE);
        assertThat(withTenant(1L, () -> instanceService.get(created.id())).status())
                .isEqualTo(MdInstanceStatus.DRAFT);
    }

    @Test
    @DisplayName("草稿删除软删实例并清理唯一键，非法状态拒绝删除")
    void deleteDraftSoftDeletesAndClearsKeys() {
        String suffix = Long.toString(System.nanoTime());
        Map<String, Object> attrs = new LinkedHashMap<>();
        attrs.put("spec", "S");
        attrs.put("unit", "个");
        attrs.put("barcode", "BC" + suffix);
        MasterDataDTO created = withTenant(1L, () -> instanceService.create(new MasterDataCreateCmd(
                "material", "DL" + suffix, "待删物料" + suffix, null, MdVisibility.ORG, attrs, "it")));
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertThat(jdbc.queryForObject(
                "select count(*) from eaio_mdm.md_instance_key where instance_id = ? and attr_code = 'barcode'",
                Integer.class, created.id())).isEqualTo(1);

        withTenant(1L, () -> {
            instanceService.delete(created.id());
            return null;
        });
        assertThat(jdbc.queryForObject("select deleted from eaio_mdm.md_instance where id = ?",
                Boolean.class, created.id())).isTrue();
        assertThat(jdbc.queryForObject(
                "select count(*) from eaio_mdm.md_instance_key where instance_id = ?",
                Integer.class, created.id())).isZero();
        assertInvalid(() -> withTenant(1L, () -> instanceService.get(created.id())),
                MdmErrorCode.MDM_INSTANCE_NOT_FOUND);
    }

    @Test
    @DisplayName("其他组织不可见实例：查询被拒")
    void submitRejectsForeignOrg() {
        String suffix = Long.toString(System.nanoTime());
        MasterDataDTO created = withTenant(1L, () -> instanceService.create(new MasterDataCreateCmd(
                "material", "OG" + suffix, "组织物料" + suffix, null, MdVisibility.ORG,
                new LinkedHashMap<>(Map.of("spec", "S", "unit", "个")), "it")));
        assertThat(created.status()).isEqualTo(MdInstanceStatus.DRAFT);
        assertInvalid(() -> withTenant(999_999L, () -> instanceService.get(created.id())),
                MdmErrorCode.MDM_INSTANCE_NOT_FOUND);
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
