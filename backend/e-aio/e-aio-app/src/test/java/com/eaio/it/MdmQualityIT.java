package com.eaio.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import javax.sql.DataSource;

import com.eaio.common.exception.BusinessException;
import com.eaio.mdm.api.MdQualityApi;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.MdQualityReportDTO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class MdmQualityIT extends IntegrationTestBase {

    @Autowired
    private MdQualityApi qualityApi;

    @Autowired
    private DataSource dataSource;

    @Test
    @DisplayName("质量报告按组织可见范围返回状态计数、必填缺失与疑似重复组数")
    void reportCountsByOrgVisibility() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        String suffix = Long.toString(System.nanoTime());
        long base = 9_000_000_000_000L + Math.abs(System.nanoTime() % 1_000_000_000L);
        long typeId = base;
        String typeCode = "qt" + suffix;
        long rootId = base + 100;
        long childId = base + 101;
        long outsiderId = base + 102;
        String dupName = "dup" + suffix;
        String archName = "arch" + suffix;

        jdbc.update("insert into eaio_mdm.md_type(id, code, name, maintain_scope)"
                + " values (?, ?, '质量测试类型', 'GLOBAL')", typeId, typeCode);
        insertAttribute(jdbc, base + 10, typeId, typeCode, "spec", true, 10, "ENABLED");
        insertAttribute(jdbc, base + 11, typeId, typeCode, "unit", true, 20, "ENABLED");
        insertAttribute(jdbc, base + 12, typeId, typeCode, "legacy", true, 30, "DISABLED");
        insertAttribute(jdbc, base + 13, typeId, typeCode, "note", false, 40, "ENABLED");

        insertOrg(jdbc, rootId, "QO" + suffix + "r", null, "/" + rootId + "/", (short) 0);
        insertOrg(jdbc, childId, "QO" + suffix + "c", rootId, "/" + rootId + "/" + childId + "/", (short) 1);
        insertOrg(jdbc, outsiderId, "QO" + suffix + "o", null, "/" + outsiderId + "/", (short) 0);
        insertOrgPath(jdbc, rootId, rootId, (short) 0);
        insertOrgPath(jdbc, rootId, childId, (short) 1);
        insertOrgPath(jdbc, childId, childId, (short) 0);
        insertOrgPath(jdbc, outsiderId, outsiderId, (short) 0);

        insertInstance(jdbc, base + 200, typeId, typeCode, "0", null, "GLOBAL", "ACTIVE",
                "{\"spec\":\"S\",\"unit\":\"个\"}", dupName, false);
        insertInstance(jdbc, base + 201, typeId, typeCode, "1", rootId, "ORG", "DRAFT", "{}", dupName, false);
        insertInstance(jdbc, base + 202, typeId, typeCode, "2", childId, "ORG", "DISABLED",
                "{\"spec\":\"S\"}", "unique" + suffix, false);
        insertInstance(jdbc, base + 203, typeId, typeCode, "3", outsiderId, "ORG", "ACTIVE",
                "{}", dupName, false);
        insertInstance(jdbc, base + 204, typeId, typeCode, "4", rootId, "ORG", "PENDING",
                "{\"spec\":\"S\",\"unit\":\"个\",\"note\":\"n\"}", dupName, false);
        insertInstance(jdbc, base + 205, typeId, typeCode, "5", rootId, "ORG", "ARCHIVED",
                "{}", archName, false);
        insertInstance(jdbc, base + 206, typeId, typeCode, "6", childId, "ORG", "MERGED",
                "{}", archName, false);
        insertInstance(jdbc, base + 207, typeId, typeCode, "7", null, "GLOBAL", "ARCHIVED",
                "{\"spec\":\"S\",\"unit\":\"个\"}", dupName, false);
        insertInstance(jdbc, base + 208, typeId, typeCode, "8", null, "GLOBAL", "ACTIVE",
                "{}", dupName, true);

        MdQualityReportDTO root = qualityApi.qualityReport(typeCode, rootId);
        assertThat(root.typeCode()).isEqualTo(typeCode);
        assertThat(root.total()).isEqualTo(7);
        assertThat(root.active()).isEqualTo(1);
        assertThat(root.disabled()).isEqualTo(1);
        assertThat(root.draft()).isEqualTo(1);
        assertThat(root.pending()).isEqualTo(1);
        assertThat(root.archived()).isEqualTo(2);
        assertThat(root.merged()).isEqualTo(1);
        assertThat(root.missingRequired()).isEqualTo(2);
        assertThat(root.duplicateCandidates()).isEqualTo(1);
        assertThat(root.generatedAt()).isNotNull();

        MdQualityReportDTO outsider = qualityApi.qualityReport(typeCode, outsiderId);
        assertThat(outsider.total()).isEqualTo(3);
        assertThat(outsider.active()).isEqualTo(2);
        assertThat(outsider.disabled()).isZero();
        assertThat(outsider.draft()).isZero();
        assertThat(outsider.pending()).isZero();
        assertThat(outsider.archived()).isEqualTo(1);
        assertThat(outsider.merged()).isZero();
        assertThat(outsider.missingRequired()).isEqualTo(1);
        assertThat(outsider.duplicateCandidates()).isEqualTo(1);

        MdQualityReportDTO all = qualityApi.qualityReport(typeCode, null);
        assertThat(all.total()).isEqualTo(8);
        assertThat(all.active()).isEqualTo(2);
        assertThat(all.disabled()).isEqualTo(1);
        assertThat(all.draft()).isEqualTo(1);
        assertThat(all.pending()).isEqualTo(1);
        assertThat(all.archived()).isEqualTo(2);
        assertThat(all.merged()).isEqualTo(1);
        assertThat(all.missingRequired()).isEqualTo(3);
        assertThat(all.duplicateCandidates()).isEqualTo(1);
    }

    @Test
    @DisplayName("未知类型查询质量报告返回 25001")
    void reportRejectsUnknownType() {
        assertThatThrownBy(() -> qualityApi.qualityReport("missing" + System.nanoTime(), null))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(MdmErrorCode.MDM_TYPE_NOT_FOUND.getCode()));
    }

    private void insertAttribute(JdbcTemplate jdbc, long id, long typeId, String typeCode, String attrCode,
            boolean required, int sortOrder, String status) {
        jdbc.update("insert into eaio_mdm.md_attribute(id, type_id, type_code, attr_code, name, data_type,"
                + " required, sort_order, status) values (?, ?, ?, ?, ?, 'STRING', ?, ?, ?)",
                id, typeId, typeCode, attrCode, attrCode, required, sortOrder, status);
    }

    private void insertOrg(JdbcTemplate jdbc, long id, String code, Long parentId, String path, short level) {
        jdbc.update("insert into eaio_iam.org_node(id, code, name, node_type, parent_id, path, level,"
                + " lifecycle, created_at, version, deleted) values (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', now(), 0, false)",
                id, code, code, parentId == null ? "GROUP" : "COMPANY", parentId, path, level);
    }

    private void insertOrgPath(JdbcTemplate jdbc, long ancestorId, long descendantId, short depth) {
        jdbc.update("insert into eaio_iam.org_node_path(ancestor_id, descendant_id, depth) values (?, ?, ?)",
                ancestorId, descendantId, depth);
    }

    private void insertInstance(JdbcTemplate jdbc, long id, long typeId, String typeCode, String codeSuffix,
            Long orgId, String visibility, String status, String attrsJson, String nameNorm, boolean deleted) {
        jdbc.update("insert into eaio_mdm.md_instance(id, type_id, type_code, code, name, name_norm, org_id,"
                + " visibility, status, attrs, version, deleted)"
                + " values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, 0, ?)",
                id, typeId, typeCode, "QC" + typeCode + codeSuffix, "质量实例" + codeSuffix, nameNorm, orgId,
                visibility, status, attrsJson, deleted);
    }
}
