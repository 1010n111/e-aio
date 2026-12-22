package com.eaio.platform.application.param;

import com.eaio.platform.api.dto.ParamDTO;
import com.eaio.platform.domain.param.ParamItem;
import com.eaio.platform.domain.param.ParamValueCipher;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface ParamDtoMapper {

    @Mapping(target = "paramValue", expression = "java(maskSecret(item))")
    ParamDTO toDto(ParamItem item);

    default String maskSecret(ParamItem item) {
        if (item == null) {
            return null;
        }
        return item.isEncrypted() ? ParamValueCipher.masked() : item.getParamValue();
    }
}
