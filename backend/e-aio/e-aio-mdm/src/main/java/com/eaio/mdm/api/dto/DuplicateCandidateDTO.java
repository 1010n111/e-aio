package com.eaio.mdm.api.dto;

import com.eaio.mdm.api.MdInstanceStatus;

public record DuplicateCandidateDTO(Long instanceId, String code, String name, String matchedBy, double score,
                                    MdInstanceStatus status) {
}
