package com.eaio.iam.api.dto;

import java.util.Map;

public record IdpSsoSaveCmd(
        Long id,
        String code,
        String name,
        String protocol,
        String issuer,
        String clientId,
        String clientSecret,
        String authorizeUrl,
        String tokenUrl,
        String jwksUrl,
        String metadataUrl,
        String certificate,
        String entityId,
        String acsUrl,
        String scopes,
        String attributeMappingJson,
        Boolean autoCreateUser,
        Boolean enabled,
        Boolean isDefault,
        Integer sortOrder,
        Map<String, Object> attributeMapping,
        String metadataXml) {
}
