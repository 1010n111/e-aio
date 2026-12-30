package com.eaio.oa.api.dto;


public record DocRevokeCmd(Long docId, String subjectType, Long subjectId,
                           String permission) {
}
