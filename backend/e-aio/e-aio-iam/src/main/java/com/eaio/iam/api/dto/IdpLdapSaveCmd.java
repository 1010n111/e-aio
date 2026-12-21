package com.eaio.iam.api.dto;

import java.util.Map;

public record IdpLdapSaveCmd(
        Long id,
        String code,
        String name,
        String host,
        Integer port,
        Boolean useSsl,
        String baseDn,
        String userDnPattern,
        String bindDn,
        String bindPassword,
        String userFilter,
        String attributeMappingJson,
        Boolean syncEnabled,
        String syncCron,
        Boolean enabled,
        Integer sortOrder,
        Map<String, Object> attributeMapping) {
}
