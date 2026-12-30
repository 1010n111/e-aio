package com.eaio.oa.api.dto;


public record DocGrantCmd(Long docId, String subjectType, Long subjectId,
                          String permission) {
}
