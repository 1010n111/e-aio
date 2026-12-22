package com.eaio.platform.application.param;

import com.eaio.platform.domain.param.ParamItem;

public record ResolvedParam(
        String key,
        String value,
        String source,
        String sourceLevel,
        boolean hotReload,
        ParamItem row) {

    public static ResolvedParam ofDefault(String key, String defaultValue) {
        return new ResolvedParam(key, defaultValue, "DEFAULT", null, true, null);
    }

    public boolean fromDefault() {
        return "DEFAULT".equals(source);
    }
}
