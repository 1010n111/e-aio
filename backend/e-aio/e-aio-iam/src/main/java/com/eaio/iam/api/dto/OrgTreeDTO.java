package com.eaio.iam.api.dto;

import java.util.List;

public record OrgTreeDTO(
        OrgNodeDTO node,
        List<OrgTreeDTO> children) {
}
