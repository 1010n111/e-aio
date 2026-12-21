package com.eaio.audit.api;

import java.util.Set;

public interface AuditSensitivePathRegistry {
    Set<String> sensitivePaths(String module);
}
