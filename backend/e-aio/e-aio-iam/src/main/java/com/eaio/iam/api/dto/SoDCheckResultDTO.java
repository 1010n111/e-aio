package com.eaio.iam.api.dto;

import java.util.List;

public record SoDCheckResultDTO(
        boolean passed,
        List<SoDConflictDTO> conflicts) {
}
