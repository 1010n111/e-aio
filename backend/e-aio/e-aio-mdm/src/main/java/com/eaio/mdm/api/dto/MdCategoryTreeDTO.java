package com.eaio.mdm.api.dto;

import java.util.List;

public record MdCategoryTreeDTO(String typeCode, List<MdCategoryDTO> nodes) {
}
