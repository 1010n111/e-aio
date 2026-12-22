package com.eaio.platform.application.dict;

import com.eaio.platform.api.dto.DictItemDTO;
import com.eaio.platform.api.dto.DictTypeDTO;
import com.eaio.platform.domain.dict.DictItem;
import com.eaio.platform.domain.dict.DictType;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface DictDtoMapper {

    @Mapping(target = "itemCount", source = "itemCount")
    DictTypeDTO toDto(DictType type, int itemCount);

    DictItemDTO toDto(DictItem item);
}
