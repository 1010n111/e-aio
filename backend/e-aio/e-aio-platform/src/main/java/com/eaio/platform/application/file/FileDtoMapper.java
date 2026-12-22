package com.eaio.platform.application.file;

import com.eaio.platform.api.dto.FileDTO;
import com.eaio.platform.domain.file.FileMetaFile;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface FileDtoMapper {

    @Mapping(target = "url", ignore = true)
    FileDTO toDto(FileMetaFile file);

    @Mapping(target = "url", source = "url")
    FileDTO toDto(FileMetaFile file, String url);
}
