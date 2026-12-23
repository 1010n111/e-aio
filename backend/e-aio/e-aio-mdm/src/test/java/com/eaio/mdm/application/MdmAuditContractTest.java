package com.eaio.mdm.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditLog;
import com.eaio.audit.api.AuditMode;
import com.eaio.mdm.application.change.MdmChangeService;
import com.eaio.mdm.application.config.MdmTypeConfigService;
import com.eaio.mdm.application.instance.MdmInstanceService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MdmAuditContractTest {

    private record Expectation(AuditAction action, AuditMode mode, String objectType,
                               boolean captureBefore, boolean captureAfter, String objectIdFragment) {
    }

    private static final Map<String, Expectation> EXPECTED = new LinkedHashMap<>();

    static {
        expect("MdmTypeConfigService#saveType", AuditAction.CONFIG, AuditMode.STRONG, "mdm_type", true, true, null);
        expect("MdmTypeConfigService#setTypeStatus", AuditAction.CONFIG, AuditMode.STRONG, "mdm_type", true, true,
                null);
        expect("MdmTypeConfigService#deleteType", AuditAction.CONFIG, AuditMode.STRONG, "mdm_type", true, true, null);
        expect("MdmTypeConfigService#saveAttribute", AuditAction.CONFIG, AuditMode.STRONG, "mdm_attribute", true,
                true, null);
        expect("MdmTypeConfigService#deleteAttribute", AuditAction.CONFIG, AuditMode.STRONG, "mdm_attribute", true,
                true, null);
        expect("MdmTypeConfigService#saveCategory", AuditAction.CONFIG, AuditMode.STRONG, "mdm_category", true, true,
                null);
        expect("MdmTypeConfigService#deleteCategory", AuditAction.CONFIG, AuditMode.STRONG, "mdm_category", true,
                true, null);
        expect("MdmTypeConfigService#saveCodeRule", AuditAction.CONFIG, AuditMode.STRONG, "mdm_code_rule", true, true,
                null);
        expect("MdmInstanceService#create", AuditAction.CREATE, AuditMode.ASYNC, "mdm_instance", false, true,
                "#result.id()");
        expect("MdmInstanceService#update", AuditAction.UPDATE, AuditMode.ASYNC, "mdm_instance", true, true, null);
        expect("MdmInstanceService#submit", AuditAction.SUBMIT, AuditMode.ASYNC, "mdm_instance", false, true, null);
        expect("MdmInstanceService#disable", AuditAction.UPDATE, AuditMode.ASYNC, "mdm_instance", true, true, null);
        expect("MdmInstanceService#enable", AuditAction.UPDATE, AuditMode.ASYNC, "mdm_instance", true, true, null);
        expect("MdmInstanceService#archive", AuditAction.ARCHIVE, AuditMode.ASYNC, "mdm_instance", true, true, null);
        expect("MdmInstanceService#delete", AuditAction.DELETE, AuditMode.ASYNC, "mdm_instance", true, false, null);
        expect("MdmInstanceService#merge", AuditAction.UPDATE, AuditMode.ASYNC, "mdm_instance", true, true,
                "survivorId");
        expect("MdmChangeService#withdraw", AuditAction.UPDATE, AuditMode.ASYNC, "mdm_change", true, true, null);
    }

    private static void expect(String key, AuditAction action, AuditMode mode, String objectType,
                               boolean before, boolean after, String objectIdFragment) {
        EXPECTED.put(key, new Expectation(action, mode, objectType, before, after, objectIdFragment));
    }

    @Test
    @DisplayName("MDM 审计注解与设计册 3.10.2 逐项一致：action/objectType/模式/快照开关/objectId")
    void auditAnnotationsMatchDesign() {
        Map<String, AuditLog> actual = new LinkedHashMap<>();
        for (Class<?> type : List.of(MdmTypeConfigService.class, MdmInstanceService.class, MdmChangeService.class)) {
            for (Method method : type.getDeclaredMethods()) {
                AuditLog annotation = method.getAnnotation(AuditLog.class);
                if (annotation != null) {
                    actual.put(type.getSimpleName() + "#" + method.getName(), annotation);
                }
            }
        }
        assertThat(actual.keySet()).containsExactlyInAnyOrderElementsOf(EXPECTED.keySet());
        for (Map.Entry<String, AuditLog> entry : actual.entrySet()) {
            AuditLog log = entry.getValue();
            Expectation expected = EXPECTED.get(entry.getKey());
            assertThat(log.module()).as(entry.getKey()).isEqualTo("mdm");
            assertThat(log.action()).as(entry.getKey()).isEqualTo(expected.action());
            assertThat(log.mode()).as(entry.getKey()).isEqualTo(expected.mode());
            assertThat(log.objectType()).as(entry.getKey()).isEqualTo(expected.objectType());
            assertThat(log.captureBefore()).as(entry.getKey()).isEqualTo(expected.captureBefore());
            assertThat(log.captureAfter()).as(entry.getKey()).isEqualTo(expected.captureAfter());
            assertThat(log.summary()).as(entry.getKey()).isNotBlank();
            if (expected.objectIdFragment() != null) {
                assertThat(log.objectIdAfter() + "|" + log.objectId())
                        .as(entry.getKey() + " objectId")
                        .contains(expected.objectIdFragment());
            } else {
                assertThat(log.objectId() + "|" + log.objectIdAfter()).as(entry.getKey() + " objectId").isNotBlank();
            }
        }
        assertThat(Arrays.stream(MdmInstanceService.class.getDeclaredMethods())
                .filter(m -> m.getAnnotation(AuditLog.class) != null).count())
                .isEqualTo(8L);
    }
}
