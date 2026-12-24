package com.eaio.mdm.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

class MdmRestContractTest {

    private static final Map<String, String> EXPECTED = new LinkedHashMap<>();

    static {
        expected("/mdm/type/GetPage", "mdm:type:list");
        expected("/mdm/type/Get", "mdm:type:view");
        expected("/mdm/type/Add", "mdm:type:add");
        expected("/mdm/type/Up", "mdm:type:up");
        expected("/mdm/type/Disable", "mdm:type:up");
        expected("/mdm/type/Enable", "mdm:type:up");
        expected("/mdm/type/Del", "mdm:type:del");
        expected("/mdm/attribute/GetPage", "mdm:attribute:list");
        expected("/mdm/attribute/Add", "mdm:attribute:add");
        expected("/mdm/attribute/Up", "mdm:attribute:up");
        expected("/mdm/attribute/Del", "mdm:attribute:del");
        expected("/mdm/category/Tree", "mdm:category:list");
        expected("/mdm/category/Add", "mdm:category:add");
        expected("/mdm/category/Up", "mdm:category:up");
        expected("/mdm/category/Del", "mdm:category:del");
        expected("/mdm/codeRule/Get", "mdm:code:view");
        expected("/mdm/codeRule/Save", "mdm:code:save");
        expected("/mdm/instance/GetPage", "mdm:instance:list");
        expected("/mdm/instance/Get", "mdm:instance:view");
        expected("/mdm/instance/Add", "mdm:instance:add");
        expected("/mdm/instance/Up", "mdm:instance:up");
        expected("/mdm/instance/Submit", "mdm:instance:submit");
        expected("/mdm/instance/Disable", "mdm:instance:disable");
        expected("/mdm/instance/Enable", "mdm:instance:enable");
        expected("/mdm/instance/Archive", "mdm:instance:archive");
        expected("/mdm/instance/Del", "mdm:instance:del");
        expected("/mdm/instance/Merge", "mdm:instance:merge");
        expected("/mdm/instance/DetectDuplicates", "mdm:dedup:detect");
        expected("/mdm/instance/History", "mdm:instance:view");
        expected("/mdm/change/GetPage", "mdm:change:list");
        expected("/mdm/change/Get", "mdm:change:view");
        expected("/mdm/change/Withdraw", "mdm:change:withdraw");
        expected("/mdm/quality/Report", "mdm:quality:report");
        expected("/mdm/meta/Enums", "isAuthenticated()");
    }

    private static void expected(String path, String authority) {
        EXPECTED.put(path, authority);
    }

    @Test
    @DisplayName("MDM REST 端点路径与 @PreAuthorize 权限串与设计册 5.1/7.3 逐项一致")
    void restEndpointsMatchDesign() {
        Map<String, String> actual = new LinkedHashMap<>();
        for (Class<?> controller : List.of(MdmConfigController.class, MdmInstanceController.class,
                MdmChangeController.class, MdmQualityController.class)) {
            RequestMapping classMapping = controller.getAnnotation(RequestMapping.class);
            assertThat(classMapping).as(controller.getSimpleName() + " @RequestMapping").isNotNull();
            String prefix = classMapping.value().length == 0 ? "" : classMapping.value()[0];
            for (Method method : controller.getDeclaredMethods()) {
                PostMapping post = method.getAnnotation(PostMapping.class);
                if (post == null) {
                    continue;
                }
                String path = prefix + post.value()[0];
                PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);
                assertThat(preAuthorize).as(path + " 缺少 @PreAuthorize").isNotNull();
                actual.put(path, preAuthorize.value());
            }
        }
        assertThat(actual.keySet()).containsExactlyInAnyOrderElementsOf(EXPECTED.keySet());
        for (Map.Entry<String, String> entry : EXPECTED.entrySet()) {
            String expectedValue = entry.getValue().startsWith("hasAuthority(")
                    ? entry.getValue() : "hasAuthority('" + entry.getValue() + "')";
            if ("isAuthenticated()".equals(entry.getValue())) {
                expectedValue = "isAuthenticated()";
            }
            assertThat(actual.get(entry.getKey())).as(entry.getKey() + " 权限串").isEqualTo(expectedValue);
        }
    }
}
