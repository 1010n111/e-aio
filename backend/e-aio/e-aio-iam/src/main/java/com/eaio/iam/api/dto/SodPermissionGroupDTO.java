package com.eaio.iam.api.dto;

import java.util.List;

public record SodPermissionGroupDTO(
        int mutualGroup,
        List<String> permissionCodes) {
}
