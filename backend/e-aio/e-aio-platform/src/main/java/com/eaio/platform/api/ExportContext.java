package com.eaio.platform.api;

import java.util.Map;

public record ExportContext(String taskId, String bizType, String templateCode, String requestJson,
        Map<String, String> parameters) {

    public ExportContext {
        parameters = parameters == null ? Map.of() : Map.copyOf(parameters);
    }
}
