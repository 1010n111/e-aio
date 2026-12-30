package com.eaio.oa.api.dto;
import java.util.List;

public record KbCategoryDTO(Long id, Long kbId, Long parentId, String name, int sortOrder,
                            String path, List<KbCategoryDTO> children) {
}
