package com.eaio.oa.api.dto;


public record KbCategorySaveCmd(Long id, Long kbId, Long parentId,
                                String name, Integer sortOrder) {
}
